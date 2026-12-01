import { Repository, CategoryId, SortOption, Release } from '../types';
import { CURATED_PROJECTS, CURATED_MCP_REPOS } from '../data/curatedProjects';

const MCP_TOPICS_SET = new Set(['mcp', 'mcp-server', 'mcp-client', 'model-context-protocol', 'fastmcp']);

/**
 * Identifies Model Context Protocol (MCP) repositories so they are scoped exclusively to AI Lab.
 */
export function isMcpRepository(repo: {
  name?: string;
  full_name?: string;
  description?: string | null;
  topics?: string[];
}): boolean {
  const topics = repo.topics || [];
  if (topics.some((t) => MCP_TOPICS_SET.has(t.toLowerCase()))) return true;
  const ident = `${repo.full_name || ''} ${repo.name || ''}`.toLowerCase();
  if (/(^|[\/_-])(fastmcp|mcp|mcp-server)([\/_-]|$)/i.test(ident)) return true;
  if (/\bmodel context protocol\b/i.test(repo.description || '')) return true;
  return false;
}

const CACHE_PREFIX = 'onegitvault_cache_v1_';
const TOKEN_KEY = 'onegitvault_github_pat';
const CACHE_TTL_MS = 6 * 60 * 60 * 1000; // 6 hours persistent cache

export interface RateLimitInfo {
  limit: number;
  remaining: number;
  resetTime: Date | null;
  searchLimit?: number;
  searchRemaining?: number;
  searchResetTime?: Date | null;
}

let currentRateLimit: RateLimitInfo = {
  limit: 60,
  remaining: 60,
  resetTime: null,
  searchLimit: 10,
  searchRemaining: 10,
  searchResetTime: null,
};

function encryptStoredToken(rawToken: string): string {
  if (!rawToken) return '';
  try {
    const encoded = encodeURIComponent(rawToken);
    let cipher = '';
    const mask = 0x5a;
    for (let i = 0; i < encoded.length; i++) {
      cipher += String.fromCharCode(encoded.charCodeAt(i) ^ mask);
    }
    return 'enc:' + btoa(cipher);
  } catch {
    return 'enc:' + btoa(rawToken);
  }
}

function decryptStoredToken(cipherToken: string): string {
  if (!cipherToken) return '';
  if (!cipherToken.startsWith('enc:')) return cipherToken;
  try {
    const raw = atob(cipherToken.slice(4));
    let plain = '';
    const mask = 0x5a;
    for (let i = 0; i < raw.length; i++) {
      plain += String.fromCharCode(raw.charCodeAt(i) ^ mask);
    }
    return decodeURIComponent(plain);
  } catch {
    try {
      return atob(cipherToken.slice(4));
    } catch {
      return '';
    }
  }
}

export function getStoredToken(): string {
  try {
    const raw = localStorage.getItem(TOKEN_KEY) || '';
    return decryptStoredToken(raw);
  } catch {
    return '';
  }
}

// Auto-seed token from system Git Credential Manager if not already set in localStorage
if (typeof window !== 'undefined' && !getStoredToken()) {
  const electronAPI = (window as any).electronAPI;
  if (electronAPI?.getSystemGitToken) {
    electronAPI.getSystemGitToken().then((token: string) => {
      if (token && !getStoredToken()) {
        setStoredToken(token);
      }
    }).catch(() => {});
  }
}

export async function setStoredToken(token: string): Promise<void> {
  try {
    if (token) {
      localStorage.setItem(TOKEN_KEY, encryptStoredToken(token.trim()));
    } else {
      localStorage.removeItem(TOKEN_KEY);
    }
    // Update live rate limit quota with new token immediately
    await checkLiveRateLimit();
  } catch (e) {
    console.error('Failed to store GitHub token', e);
  }
}

export function getCurrentRateLimit(): RateLimitInfo {
  const now = Date.now();
  if (currentRateLimit.resetTime && now >= currentRateLimit.resetTime.getTime()) {
    currentRateLimit.remaining = currentRateLimit.limit;
  }
  if (currentRateLimit.searchResetTime && now >= currentRateLimit.searchResetTime.getTime()) {
    currentRateLimit.searchRemaining = currentRateLimit.searchLimit || 30;
  }
  return currentRateLimit;
}

export function getHeaders(token?: string): HeadersInit {
  const t = token !== undefined ? token : getStoredToken();
  const headers: Record<string, string> = {
    Accept: 'application/vnd.github.v3+json',
    'User-Agent': 'OneGitVault-Desktop',
  };
  if (t && t.trim()) {
    const cleanToken = t.trim().replace(/^(Bearer|token)\s+/i, '');
    headers.Authorization = `Bearer ${cleanToken}`;
  }
  return headers;
}

export const AUTH_INVALID_EVENT = 'ogv:auth_invalid';

export function handleAuthFailure(reason: string = 'GitHub token expired or invalid'): void {
  if (!getStoredToken()) return;
  console.warn(`[OneGitVault Desktop Auth] ${reason}. Clearing expired token and switching to public guest access.`);
  try {
    localStorage.removeItem(TOKEN_KEY);
    sessionStorage.setItem('ogv_last_auth_error', reason);
  } catch {}

  currentRateLimit = {
    ...currentRateLimit,
    limit: 60,
    searchLimit: 10,
  };
  if (onRateLimitChange) {
    onRateLimitChange(currentRateLimit);
  }
  try {
    window.dispatchEvent(new CustomEvent(AUTH_INVALID_EVENT, { detail: { reason } }));
  } catch {}
}

export async function fetchGitHubWithAuthFallback(
  url: string,
  init?: RequestInit,
  allowPublicRetry: boolean = true
): Promise<Response> {
  const customHeaders = init?.headers ? new Headers(init.headers) : new Headers(getHeaders());
  const hadAuth = customHeaders.has('Authorization');

  let res: Response;
  try {
    res = await fetch(url, { ...init, headers: customHeaders });
  } catch (err) {
    throw err;
  }

  if (res.status === 401 && hadAuth) {
    console.warn(`[OneGitVault Desktop Auth] 401 Unauthorized for ${url}. Invalidating token.`);
    handleAuthFailure('GitHub token expired or invalid — switched to guest mode');

    if (allowPublicRetry) {
      const publicHeaders = new Headers(init?.headers || {});
      publicHeaders.delete('Authorization');
      if (!publicHeaders.has('Accept')) {
        publicHeaders.set('Accept', 'application/vnd.github.v3+json');
      }
      console.log(`[OneGitVault Desktop Auth] Retrying ${url} with public guest access...`);
      const retryRes = await fetch(url, { ...init, headers: publicHeaders });
      updateRateLimitFromHeaders(retryRes.headers);
      return retryRes;
    }
  }

  updateRateLimitFromHeaders(res.headers);
  return res;
}

/**
 * Checks if the authenticated user has starred a repository on GitHub.
 * Returns true if starred (204 No Content), false otherwise.
 */
export async function checkIsRepoStarred(fullName: string): Promise<boolean> {
  const token = getStoredToken();
  if (!token) return false;

  try {
    const res = await fetch(`https://api.github.com/user/starred/${fullName}`, {
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: 'application/vnd.github.v3+json',
      },
    });
    return res.status === 204;
  } catch (e) {
    console.warn(`Failed to check starred status for ${fullName}:`, e);
    return false;
  }
}

/**
 * Stars a repository on GitHub for the authenticated user.
 * Returns true if successful (204 No Content).
 */
export async function starRepository(fullName: string): Promise<boolean> {
  const token = getStoredToken();
  if (!token) return false;

  try {
    const res = await fetch(`https://api.github.com/user/starred/${fullName}`, {
      method: 'PUT',
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: 'application/vnd.github.v3+json',
        'Content-Length': '0',
      },
    });
    return res.status === 204;
  } catch (e) {
    console.error(`Failed to star repository ${fullName}:`, e);
    return false;
  }
}

/**
 * Unstars a repository on GitHub for the authenticated user.
 * Returns true if successful (204 No Content).
 */
export async function unstarRepository(fullName: string): Promise<boolean> {
  const token = getStoredToken();
  if (!token) return false;

  try {
    const res = await fetch(`https://api.github.com/user/starred/${fullName}`, {
      method: 'DELETE',
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: 'application/vnd.github.v3+json',
      },
    });
    return res.status === 204;
  } catch (e) {
    console.error(`Failed to unstar repository ${fullName}:`, e);
    return false;
  }
}

type RateLimitListener = (info: RateLimitInfo) => void;
let onRateLimitChange: RateLimitListener | null = null;

export function setRateLimitListener(listener: RateLimitListener): void {
  onRateLimitChange = listener;
}

function updateRateLimitFromHeaders(headers: Headers): void {
  const resource = headers.get('x-ratelimit-resource');
  const limit = headers.get('x-ratelimit-limit');
  const remaining = headers.get('x-ratelimit-remaining');
  const reset = headers.get('x-ratelimit-reset');

  if (limit && remaining) {
    const parsedLimit = parseInt(limit, 10);
    const parsedRemaining = parseInt(remaining, 10);
    const parsedReset = reset ? new Date(parseInt(reset, 10) * 1000) : null;

    if (resource === 'search' || parsedLimit <= 30) {
      // GitHub Search API rate limit pool (30 req/min authenticated, 10 req/min unauthenticated)
      currentRateLimit = {
        ...currentRateLimit,
        searchLimit: parsedLimit,
        searchRemaining: parsedRemaining,
        searchResetTime: parsedReset,
      };
    } else {
      // GitHub Core API rate limit pool (5,000 req/hr authenticated, 60 req/hr unauthenticated)
      currentRateLimit = {
        ...currentRateLimit,
        limit: parsedLimit,
        remaining: parsedRemaining,
        resetTime: parsedReset,
      };
    }

    if (onRateLimitChange) {
      onRateLimitChange(currentRateLimit);
    }
  }
}

const inFlightRequests = new Map<string, Promise<any>>();

export function deduplicatedFetch<T>(key: string, fetcher: () => Promise<T>): Promise<T> {
  const existing = inFlightRequests.get(key);
  if (existing) {
    return existing as Promise<T>;
  }
  const promise = fetcher().finally(() => {
    inFlightRequests.delete(key);
  });
  inFlightRequests.set(key, promise);
  return promise;
}

let lastRateLimitCheck = 0;

/**
 * Queries GitHub's /rate_limit endpoint with 15s throttle and in-flight deduplication.
 * Note: Accessing this endpoint does NOT count against your rate limit.
 */
export async function checkLiveRateLimit(force: boolean = false): Promise<RateLimitInfo> {
  const now = Date.now();
  if (!force && now - lastRateLimitCheck < 15000) {
    return currentRateLimit;
  }
  lastRateLimitCheck = now;

  return deduplicatedFetch('desktop_rate_limit', async () => {
    const token = getStoredToken();
    const headers: Record<string, string> = {
      Accept: 'application/vnd.github.v3+json',
    };
    if (token) {
      headers.Authorization = `Bearer ${token}`;
    }

    try {
      let res = await fetch('https://api.github.com/rate_limit', { headers });
      if (res.status === 401 && token) {
        console.warn('[OneGitVault Desktop Auth] 401 from /rate_limit. Invalidating token.');
        handleAuthFailure('GitHub token expired or invalid');
        res = await fetch('https://api.github.com/rate_limit', {
          headers: { Accept: 'application/vnd.github.v3+json' },
        });
      }

      if (res.ok) {
        const data = await res.json();
        const core = data?.resources?.core || data?.rate;
        const search = data?.resources?.search;
        const activeToken = getStoredToken();
        if (core) {
          currentRateLimit = {
            limit: core.limit ?? (activeToken ? 5000 : 60),
            remaining: core.remaining ?? 60,
            resetTime: core.reset ? new Date(core.reset * 1000) : null,
            searchLimit: search?.limit ?? (activeToken ? 30 : 10),
            searchRemaining: search?.remaining ?? (activeToken ? 30 : 10),
            searchResetTime: search?.reset ? new Date(search.reset * 1000) : null,
          };
          if (onRateLimitChange) {
            onRateLimitChange(currentRateLimit);
          }
        }
      }
    } catch (e) {
      console.warn('Failed to query live GitHub rate limit', e);
    }
    return currentRateLimit;
  });
}

export interface FetchResult {
  repositories: Repository[];
  isOfflineFallback: boolean;
  totalCount: number;
  hasMore: boolean;
  page: number;
  isRateLimited?: boolean;
  rateLimitResetSec?: number;
}

/**
 * Builds valid GitHub Search API queries with grouped boolean logic.
 * Consolidates related topics and sub-genres into single queries.
 */
export function buildSearchQuery(
  category: CategoryId,
  searchQuery: string = '',
  language: string = '',
  minStars: number = 0
): string {
  const qParts: string[] = [];

  // 1. Search Query keyword(s)
  if (searchQuery.trim()) {
    qParts.push(searchQuery.trim());
  }

  // 2. Category Topic Qualifier with grouped boolean logic
  switch (category) {
    case 'ai-ml':
      qParts.push('ai machine-learning OR deep-learning OR llm');
      break;
    case 'llm-evals':
      qParts.push('llm-evaluation OR prompt-injection OR synthetic-data OR red-teaming in:name,description,topics');
      break;
    case 'web-frameworks':
      qParts.push('web react OR vue OR svelte OR angular OR frontend');
      break;
    case 'devops-cloud':
      qParts.push('devops docker OR kubernetes OR cloud');
      break;
    case 'developer-tools':
      qParts.push('developer-tools OR cli OR compiler OR debugger');
      break;
    case 'databases':
      qParts.push('database sql OR nosql OR redis OR postgresql');
      break;
    case 'mobile-crossplatform':
      qParts.push('mobile flutter OR react-native OR desktop OR kotlin');
      break;
    case 'cybersecurity':
      qParts.push('security vpn OR privacy OR cryptography');
      break;
    case 'android-apks':
      qParts.push('android (app OR apk OR client OR android-app)');
      break;
    case 'videography-media':
      qParts.push('media video OR audio OR ffmpeg OR streaming');
      break;
    case 'all':
    default:
      break;
  }

  // 3. Language Filter
  if (language && language.trim()) {
    const lang = language.trim().toLowerCase();
    if (lang === 'c++') {
      qParts.push('language:cpp');
    } else if (lang === 'c#') {
      qParts.push('language:csharp');
    } else if (lang.includes(' ')) {
      qParts.push(`language:"${lang}"`);
    } else {
      qParts.push(`language:${lang}`);
    }
  }

  // 4. Min Stars Qualifier
  if (minStars > 0) {
    qParts.push(`stars:>=${minStars}`);
  }

  // 5. If query has no qualifiers, query open-source repos with stars:>=0
  if (qParts.length === 0) {
    qParts.push('stars:>=0');
  }

  return qParts.join(' ');
}

export async function fetchRepositories(
  category: CategoryId,
  searchQuery: string = '',
  sortBy: SortOption = 'stars',
  page: number = 1,
  language: string = '',
  minStars: number = 0,
  perPage: number = 40,
  forceRefresh: boolean = false
): Promise<FetchResult> {
  const token = getStoredToken();
  const headers: HeadersInit = {
    Accept: 'application/vnd.github.v3+json',
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const query = buildSearchQuery(category, searchQuery, language, minStars);
  const sortParam = sortBy === 'updated' ? 'updated' : sortBy === 'forks' ? 'forks' : 'stars';
  const url = `https://api.github.com/search/repositories?q=${encodeURIComponent(query)}&sort=${sortParam}&order=desc&per_page=${perPage}&page=${page}`;

  const cacheKey = `${CACHE_PREFIX}${query}_${sortParam}_${page}_${perPage}`;

  // Try reading from persistent localStorage (instant 0ms response on launch) unless forceRefresh is true
  if (!forceRefresh) {
    try {
      const cachedStr = localStorage.getItem(cacheKey);
      if (cachedStr) {
        const cached = JSON.parse(cachedStr);
        if (Date.now() - (cached.timestamp || 0) < CACHE_TTL_MS && Array.isArray(cached.repositories) && cached.repositories.length > 0) {
          const cleanCached = cached.repositories.filter((r: Repository) => !isMcpRepository(r));
          return {
            repositories: cleanCached,
            isOfflineFallback: false,
            totalCount: cached.totalCount || cleanCached.length,
            hasMore: cached.hasMore ?? (page * perPage < (cached.totalCount || 0)),
            page,
          };
        }
      }
    } catch (e) {
      // ignore storage errors
    }
  }

  try {
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 9000); // 9s timeout for GitHub Search API

    const res = await fetchGitHubWithAuthFallback(url, { headers, signal: controller.signal });
    clearTimeout(timeoutId);

    if (!res.ok) {
      console.warn(`GitHub API search failed (${res.status} ${res.statusText}) for query "${query}".`);

      const isRateLimited = res.status === 403 || res.status === 429;
      // If page > 1 and rate limited (e.g. 30 search reqs/min reached): NEVER kill stream or fallback to empty array
      if (page > 1 && isRateLimited) {
        const retryAfter = res.headers.get('retry-after');
        const resetHeader = res.headers.get('x-ratelimit-reset');
        let waitSec = 30;
        if (retryAfter) {
          waitSec = parseInt(retryAfter, 10);
        } else if (resetHeader) {
          const resetTime = parseInt(resetHeader, 10) * 1000;
          waitSec = Math.max(5, Math.ceil((resetTime - Date.now()) / 1000));
        }
        return {
          repositories: [],
          isOfflineFallback: false,
          totalCount: 0,
          hasMore: true, // Keep stream open!
          page,
          isRateLimited: true,
          rateLimitResetSec: waitSec,
        };
      }

      return getFallbackResults(category, searchQuery, sortBy, page, perPage, language, minStars);
    }

    const data = await res.json();
    const totalCount = data.total_count || 0;
    const items = data.items || [];

    const mapped: Repository[] = items
      .map((item: any) => ({
        id: item.id,
        name: item.name,
        full_name: item.full_name,
        owner: {
          login: item.owner?.login || '',
          avatar_url: item.owner?.avatar_url || '',
          html_url: item.owner?.html_url || '',
        },
        description: item.description,
        html_url: item.html_url,
        homepage: item.homepage,
        stargazers_count: item.stargazers_count,
        forks_count: item.forks_count,
        open_issues_count: item.open_issues_count,
        language: item.language,
        topics: item.topics || [],
        updated_at: item.updated_at,
        created_at: item.created_at,
        category: category,
        license: item.license
          ? {
              key: item.license.key,
              name: item.license.name,
              spdx_id: item.license.spdx_id,
            }
          : null,
      }))
      .filter((r: Repository) => !isMcpRepository(r));

    const hasMore = items.length === perPage && page * perPage < Math.min(totalCount, 1000);

    // Save to persistent cache
    try {
      localStorage.setItem(
        cacheKey,
        JSON.stringify({
          repositories: mapped,
          totalCount,
          hasMore,
          timestamp: Date.now(),
        })
      );
    } catch (e) {
      // ignore cache errors
    }

    return {
      repositories: mapped,
      isOfflineFallback: false,
      totalCount,
      hasMore,
      page,
    };
  } catch (error) {
    console.warn('Network or API request failed:', error);
    if (page > 1) {
      return {
        repositories: [],
        isOfflineFallback: false,
        totalCount: 0,
        hasMore: true,
        page,
        isRateLimited: true,
        rateLimitResetSec: 15,
      };
    }
    return getFallbackResults(category, searchQuery, sortBy, page, perPage, language, minStars);
  }
}

function getFallbackResults(
  category: CategoryId,
  searchQuery: string,
  sortBy: SortOption,
  page: number,
  perPage: number,
  language: string = '',
  minStars: number = 0
): FetchResult {
  let list = [...CURATED_PROJECTS];

  if (category !== 'all') {
    list = list.filter((item) => item.category === category);
  }

  if (language) {
    list = list.filter(
      (item) => item.language && item.language.toLowerCase() === language.toLowerCase()
    );
  }

  if (minStars > 0) {
    list = list.filter((item) => (item.stargazers_count || 0) >= minStars);
  }

  if (searchQuery.trim()) {
    const q = searchQuery.toLowerCase().trim();
    list = list.filter(
      (item) =>
        item.name.toLowerCase().includes(q) ||
        item.full_name.toLowerCase().includes(q) ||
        (item.description && item.description.toLowerCase().includes(q)) ||
        item.topics.some((t) => t.toLowerCase().includes(q)) ||
        (item.language && item.language.toLowerCase().includes(q))
    );
  }

  if (sortBy === 'stars') {
    list.sort((a, b) => b.stargazers_count - a.stargazers_count);
  } else if (sortBy === 'forks') {
    list.sort((a, b) => b.forks_count - a.forks_count);
  } else if (sortBy === 'updated') {
    list.sort((a, b) => new Date(b.updated_at).getTime() - new Date(a.updated_at).getTime());
  }

  const start = (page - 1) * perPage;
  const pagedList = list.slice(start, start + perPage);

  return {
    repositories: pagedList,
    isOfflineFallback: true,
    totalCount: list.length,
    hasMore: start + perPage < list.length,
    page,
  };
}

const desktopTrendingCache = new Map<string, { data: Repository[]; timestamp: number }>();
const desktopReleasesCache = new Map<string, { data: Release[]; timestamp: number }>();

export interface DesktopCompleteRepoDetails {
  releases: Release[];
  isStarred?: boolean;
}

/**
 * GraphQL Query Aggregator: Groups releases, release assets, and star status
 * into a SINGLE network request costing 1 point instead of multiple REST calls.
 */
export async function fetchRepoCompleteDetails(fullName: string): Promise<DesktopCompleteRepoDetails | null> {
  const token = getStoredToken();
  if (!token) return null;

  const parts = fullName.split('/');
  if (parts.length !== 2) return null;
  const [owner, name] = parts;

  return deduplicatedFetch(`desktop_gql_${fullName.toLowerCase()}`, async () => {
    try {
      const cleanToken = token.trim().replace(/^(Bearer|token)\s+/i, '');
      const query = `
        query DesktopRepoDetails($owner: String!, $name: String!) {
          repository(owner: $owner, name: $name) {
            viewerHasStarred
            releases(first: 10, orderBy: {field: CREATED_AT, direction: DESC}) {
              nodes {
                id
                name
                tagName
                publishedAt
                description
                isPrerelease
                isDraft
                releaseAssets(first: 30) {
                  nodes {
                    id
                    name
                    size
                    downloadCount
                    downloadUrl
                    contentType
                  }
                }
              }
            }
          }
        }
      `;

      const res = await fetch('https://api.github.com/graphql', {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${cleanToken}`,
          'Content-Type': 'application/json',
          Accept: 'application/json',
        },
        body: JSON.stringify({ query, variables: { owner, name } }),
      });

      updateRateLimitFromHeaders(res.headers);
      if (!res.ok) return null;

      const body = await res.json();
      const r = body?.data?.repository;
      if (!r) return null;

      const releases: Release[] = (r.releases?.nodes || []).map((node: any) => ({
        id: node.id,
        tag_name: node.tagName,
        name: node.name || node.tagName,
        published_at: node.publishedAt,
        body: node.description || '',
        prerelease: node.isPrerelease || false,
        draft: node.isDraft || false,
        assets: (node.releaseAssets?.nodes || []).map((a: any) => ({
          id: a.id,
          name: a.name,
          size: a.size || 0,
          download_count: a.downloadCount || 0,
          browser_download_url: a.downloadUrl,
          content_type: a.contentType || '',
        })),
      }));

      desktopReleasesCache.set(fullName.toLowerCase().trim(), { data: releases, timestamp: Date.now() });

      return {
        releases,
        isStarred: r.viewerHasStarred,
      };
    } catch {
      return null;
    }
  });
}

/**
 * Fetches recent GitHub releases and their downloadable binary assets
 */
export async function fetchRepositoryReleases(fullName: string): Promise<Release[]> {
  const normKey = fullName.toLowerCase().trim();
  const cached = desktopReleasesCache.get(normKey);
  if (cached && Date.now() - cached.timestamp < 60 * 60 * 1000) {
    return cached.data;
  }

  const token = getStoredToken();
  const headers: HeadersInit = {
    Accept: 'application/vnd.github.v3+json',
    'User-Agent': 'OneGitVault-Desktop',
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  try {
    const res = await fetch(`https://api.github.com/repos/${fullName}/releases?per_page=10`, {
      headers,
    });
    updateRateLimitFromHeaders(res.headers);
    if (!res.ok) {
      return cached ? cached.data : [];
    }
    const data = await res.json();
    if (Array.isArray(data)) {
      const releases = data as Release[];
      desktopReleasesCache.set(normKey, { data: releases, timestamp: Date.now() });
      return releases;
    }
    return [];
  } catch (e) {
    console.error(`Failed to fetch releases for ${fullName}`, e);
    return cached ? cached.data : [];
  }
}

/**
 * Fetches live trending GitHub repositories for the selected period & language
 */
export async function fetchTrendingRepositories(
  period: 'daily' | 'weekly' | 'monthly' = 'daily',
  language?: string
): Promise<Repository[]> {
  const cacheKey = `desktop_trending_${period}_${language || 'all'}`;
  const cached = desktopTrendingCache.get(cacheKey);
  if (cached && Date.now() - cached.timestamp < 2 * 60 * 60 * 1000) {
    return cached.data;
  }

  const now = new Date();
  let daysAgo = 3;
  if (period === 'weekly') daysAgo = 7;
  if (period === 'monthly') daysAgo = 30;

  const targetDate = new Date(now.getTime() - daysAgo * 24 * 60 * 60 * 1000);
  const dateStr = targetDate.toISOString().split('T')[0];

  let query = `created:>=${dateStr}`;
  if (language) {
    query += ` language:${language}`;
  }

  const token = getStoredToken();
  const headers: HeadersInit = {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'OneGitVault-Desktop',
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const url = `https://api.github.com/search/repositories?q=${encodeURIComponent(query)}&sort=stars&order=desc&per_page=30`;
  try {
    const res = await fetch(url, { headers });
    updateRateLimitFromHeaders(res.headers);
    if (res.ok) {
      const data = await res.json();
      const items = data.items || [];
      const mapped = items.map((item: any) => ({
        id: item.id,
        name: item.name,
        full_name: item.full_name,
        owner: {
          login: item.owner?.login || '',
          avatar_url: item.owner?.avatar_url || '',
          html_url: item.owner?.html_url || '',
        },
        description: item.description,
        html_url: item.html_url,
        homepage: item.homepage,
        stargazers_count: item.stargazers_count,
        forks_count: item.forks_count,
        open_issues_count: item.open_issues_count,
        language: item.language,
        topics: item.topics || [],
        updated_at: item.updated_at,
        created_at: item.created_at,
        category: 'all',
        license: item.license
          ? {
              key: item.license.key,
              name: item.license.name,
              spdx_id: item.license.spdx_id,
            }
          : null,
      }));
      desktopTrendingCache.set(cacheKey, { data: mapped, timestamp: Date.now() });
      return mapped;
    }
  } catch (e) {
    console.error('Failed to fetch trending repos from GitHub', e);
  }

  // Graceful fallback to top curated projects
  let fallback = CURATED_PROJECTS;
  if (language) {
    fallback = fallback.filter((r) => r.language?.toLowerCase() === language.toLowerCase());
  }
  return fallback.slice(0, 20);
}

function mapGitHubRepoItem(item: any, category: CategoryId = 'ai-ml'): Repository {
  return {
    id: item.id,
    name: item.name,
    full_name: item.full_name,
    owner: {
      login: item.owner?.login || '',
      avatar_url: item.owner?.avatar_url || '',
      html_url: item.owner?.html_url || '',
    },
    description: item.description,
    html_url: item.html_url,
    homepage: item.homepage,
    stargazers_count: item.stargazers_count,
    forks_count: item.forks_count,
    open_issues_count: item.open_issues_count,
    language: item.language,
    topics: item.topics || [],
    updated_at: item.updated_at,
    created_at: item.created_at,
    category,
    license: item.license
      ? {
          key: item.license.key,
          name: item.license.name,
          spdx_id: item.license.spdx_id,
        }
      : null,
  };
}

async function fetchAiLabScopedSearch(
  cacheScope: string,
  baseQuery: string,
  sortBy: 'stars' | 'updated',
  page: number,
  perPage: number,
  category: CategoryId,
  filterFallback: () => Repository[]
): Promise<FetchResult> {
  const cacheKey = `${CACHE_PREFIX}${cacheScope}_${baseQuery}_${sortBy}_${page}_${perPage}`;
  try {
    const cachedStr = localStorage.getItem(cacheKey);
    if (cachedStr) {
      const cached = JSON.parse(cachedStr);
      if (Date.now() - (cached.timestamp || 0) < CACHE_TTL_MS && Array.isArray(cached.repositories) && cached.repositories.length > 0) {
        return {
          repositories: cached.repositories,
          isOfflineFallback: false,
          totalCount: cached.totalCount || cached.repositories.length,
          hasMore: Boolean(cached.hasMore),
          page,
        };
      }
    }
  } catch {}

  const url = `https://api.github.com/search/repositories?q=${encodeURIComponent(baseQuery)}&sort=${sortBy}&order=desc&per_page=${perPage}&page=${page}`;
  try {
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 9000);
    const res = await fetchGitHubWithAuthFallback(url, { signal: controller.signal });
    clearTimeout(timeoutId);

    if (res.ok) {
      const data = await res.json();
      const totalCount = data.total_count || 0;
      const items = data.items || [];
      const mapped = items.map((item: any) => mapGitHubRepoItem(item, category));
      const hasMore = items.length === perPage && page * perPage < Math.min(totalCount, 1000);

      try {
        localStorage.setItem(
          cacheKey,
          JSON.stringify({ repositories: mapped, totalCount, hasMore, timestamp: Date.now() })
        );
      } catch {}

      return {
        repositories: mapped,
        isOfflineFallback: false,
        totalCount,
        hasMore,
        page,
      };
    }
  } catch (e) {
    console.warn(`AI Lab search (${cacheScope}) failed, using curated fallback:`, e);
  }

  const fallback = filterFallback();
  return {
    repositories: page === 1 ? fallback : [],
    isOfflineFallback: true,
    totalCount: fallback.length,
    hasMore: false,
    page,
  };
}

/**
 * Dedicated GitHub repository fetcher strictly for AI Lab's MCP Hub section.
 * MCP repositories are surfaced exclusively inside AI Lab rather than Explore.
 */
export async function fetchAiLabMcpRepositories(
  domainFilter: 'all' | 'database' | 'hardware' | 'crm' | 'figma' | 'fastmcp' = 'all',
  searchQuery: string = '',
  sortBy: 'stars' | 'updated' = 'stars',
  page: number = 1,
  perPage: number = 24
): Promise<FetchResult> {
  let baseQuery = 'mcp OR fastmcp OR model-context-protocol in:name,description,topics stars:>=50';
  if (searchQuery.trim()) {
    const clean = searchQuery.trim().replace(/[^\w\s./-]/g, '');
    baseQuery = `${clean} mcp OR ${clean} fastmcp in:name,description,topics`;
  } else {
    switch (domainFilter) {
      case 'database':
        baseQuery = 'mcp database OR mcp sqlite OR mcp duckdb OR mcp postgres in:name,description,topics';
        break;
      case 'hardware':
        baseQuery = 'mcp raspberry OR mcp arduino OR mcp gpio OR mcp serial in:name,description,topics';
        break;
      case 'crm':
        baseQuery = 'mcp crm OR mcp salesforce OR mcp hubspot OR mcp jira in:name,description,topics';
        break;
      case 'figma':
        baseQuery = 'mcp figma OR mcp design tokens in:name,description,topics';
        break;
      case 'fastmcp':
        baseQuery = 'fastmcp in:name,description,topics';
        break;
      case 'all':
      default:
        break;
    }
  }

  return fetchAiLabScopedSearch('ailab_mcp', baseQuery, sortBy, page, perPage, 'ai-ml', () => {
    let list = [...CURATED_MCP_REPOS];
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase().trim();
      return list.filter(
        (r) =>
          r.full_name.toLowerCase().includes(q) ||
          (r.description && r.description.toLowerCase().includes(q)) ||
          r.topics.some((t) => t.toLowerCase().includes(q))
      );
    }
    if (domainFilter === 'database') list = list.filter((r) => /sql|db|postgres|supabase/i.test(`${r.name} ${r.description || ''} ${r.topics.join(' ')}`));
    else if (domainFilter === 'crm') list = list.filter((r) => /jira|atlassian|github|cloudflare|crm/i.test(`${r.name} ${r.description || ''}`));
    else if (domainFilter === 'figma') list = list.filter((r) => /figma|design/i.test(`${r.name} ${r.description || ''}`));
    else if (domainFilter === 'fastmcp') list = list.filter((r) => /fastmcp|python/i.test(`${r.name} ${r.language || ''} ${r.description || ''}`));
    return list.length > 0 ? list : CURATED_MCP_REPOS;
  });
}

/**
 * Dedicated live GitHub repository fetcher for AI Lab's AI Testing & Safety section.
 */
export async function fetchAiLabEvalRepositories(
  evalFilter: 'all' | 'security' | 'rag' | 'synthetic' | 'guardrails' = 'all',
  searchQuery: string = '',
  sortBy: 'stars' | 'updated' = 'stars',
  page: number = 1,
  perPage: number = 24
): Promise<FetchResult> {
  let baseQuery = 'llm-evaluation OR prompt-injection OR synthetic-data OR llm-safety in:name,description,topics stars:>=50';
  if (searchQuery.trim()) {
    const clean = searchQuery.trim().replace(/[^\w\s./-]/g, '');
    baseQuery = `${clean} llm evaluation OR ${clean} guardrails OR ${clean} prompt in:name,description,topics`;
  } else {
    switch (evalFilter) {
      case 'security':
        baseQuery = 'prompt-injection OR llm-security OR red-teaming llm in:name,description,topics';
        break;
      case 'rag':
        baseQuery = 'llm-evaluation OR rag evaluation OR hallucination benchmark in:name,description,topics';
        break;
      case 'synthetic':
        baseQuery = 'synthetic-data llm OR distilabel OR dataset generation llm in:name,description,topics';
        break;
      case 'guardrails':
        baseQuery = 'llm guardrails OR llm observability OR ai safety in:name,description,topics';
        break;
      case 'all':
      default:
        break;
    }
  }

  return fetchAiLabScopedSearch('ailab_eval', baseQuery, sortBy, page, perPage, 'llm-evals', () => {
    let list = CURATED_PROJECTS.filter((r) => r.category === 'llm-evals');
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase().trim();
      return list.filter(
        (r) =>
          r.full_name.toLowerCase().includes(q) ||
          (r.description && r.description.toLowerCase().includes(q)) ||
          r.topics.some((t) => t.toLowerCase().includes(q))
      );
    }
    if (evalFilter === 'security') list = list.filter((r) => /security|injection|red-team|garak|jailbreak|guard/i.test(`${r.name} ${r.description || ''} ${r.topics.join(' ')}`));
    else if (evalFilter === 'rag') list = list.filter((r) => /rag|eval|bench|dspy|faithfulness|hallucination/i.test(`${r.name} ${r.description || ''}`));
    else if (evalFilter === 'synthetic') list = list.filter((r) => /synthetic|data|cleanlab|ragas|distilabel/i.test(`${r.name} ${r.description || ''} ${r.topics.join(' ')}`));
    else if (evalFilter === 'guardrails') list = list.filter((r) => /guardrail|observability|langfuse|phoenix|trulens/i.test(`${r.name} ${r.description || ''}`));
    return list;
  });
}
