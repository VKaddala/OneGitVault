// ─── Shared Watch Room Engine (Mutual Paired Secret Gists) ─────────────────────────────────────────
// Enables two friends to collaboratively watch GitHub repositories with zero external backend.
// Each user writes ONLY to their own unlisted Secret Gist (`onegitvault-shared-room.json`) and pulls
// their friend's paired Gist read-only, merging both lists + notes locally in Vault.

import { Repository } from '../types';
import {
  fetchGistWithFallback,
  sanitizeToken,
  SHARED_ROOM_GIST_FILENAME,
} from './gistSync';
import { fetchGitHubWithAuthFallback } from './githubApi';

export const SHARED_ROOMS_STORAGE_KEY = 'ogv_shared_watch_rooms_v1';
const ROOM_SCHEMA = 'onegitvault-shared-room/v1';
const GIST_ID_RE = /^[a-zA-Z0-9]{20,64}$/;
const REPO_NAME_RE = /^[a-zA-Z0-9_.-]{1,100}\/[a-zA-Z0-9_.-]{1,100}$/;

export interface SharedRoomRepoItem {
  repo: Repository;
  addedBy: string;
  addedAt: string;
  note?: string;
}

export interface SharedRoomPayload {
  schema: 'onegitvault-shared-room/v1';
  roomName: string;
  ownerLogin: string;
  updatedAt: string;
  items: SharedRoomRepoItem[];
  partnerGistId?: string;
  partnerLabel?: string;
}

export interface SharedVaultRoom {
  id: string;
  roomName: string;
  myGistId?: string;
  myLabel: string;
  myItems: SharedRoomRepoItem[];
  friendGistId?: string;
  friendLabel: string;
  friendItems: SharedRoomRepoItem[];
  lastSyncedAt?: string;
  createdAt: string;
}

export interface MergedSharedRepo {
  key: string;
  repo: Repository;
  inMine: boolean;
  inFriend: boolean;
  status: 'both' | 'mine' | 'friend';
  myItem?: SharedRoomRepoItem;
  friendItem?: SharedRoomRepoItem;
  latestAddedAt: string;
}

export interface SharedSyncResult {
  ok: boolean;
  room: SharedVaultRoom;
  message: string;
  shareCode?: string;
  warning?: string;
}

let cachedViewerLogin = '';

function stablePositiveId(rawId: unknown, fullName: string): number {
  const num = Number(rawId);
  if (Number.isFinite(num) && num > 0) return Math.floor(num);
  let hash = 2166136261;
  for (let i = 0; i < fullName.length; i++) {
    hash ^= fullName.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0) || 1;
}

function sanitizeSafeUrl(rawUrl: unknown, fallbackUrl: string): string {
  if (typeof rawUrl !== 'string' || !rawUrl.trim()) return fallbackUrl;
  try {
    const parsed = new URL(rawUrl.trim());
    if (parsed.protocol === 'https:' || parsed.protocol === 'http:') {
      return parsed.toString();
    }
  } catch {}
  return fallbackUrl;
}

/** Normalizes any GitHub repo object or shared snapshot into Android Repository shape. */
export function sanitizeSharedRepo(raw: any): Repository | null {
  if (!raw || typeof raw !== 'object') return null;
  const fullName = typeof raw.full_name === 'string' ? raw.full_name.trim() : '';
  if (!REPO_NAME_RE.test(fullName) || fullName.includes('..')) return null;

  const [fallbackOwner, fallbackName] = fullName.split('/');
  const name = typeof raw.name === 'string' && raw.name.trim() ? raw.name.trim() : fallbackName;
  const ownerLogin =
    typeof raw.owner?.login === 'string' && raw.owner.login.trim()
      ? raw.owner.login.trim()
      : fallbackOwner;
  const safeHtml = sanitizeSafeUrl(raw.html_url, `https://github.com/${fullName}`);
  const safeAvatar = sanitizeSafeUrl(
    raw.owner?.avatar_url,
    `https://github.com/${encodeURIComponent(ownerLogin)}.png?size=80`
  );
  const nowIso = new Date().toISOString();
  const stars = Math.max(0, Number(raw.stargazers_count) || 0);
  const topics = Array.isArray(raw.topics)
    ? raw.topics.filter((t: any) => typeof t === 'string').slice(0, 20)
    : [];

  return {
    id: stablePositiveId(raw.id, fullName),
    name,
    full_name: fullName,
    description: typeof raw.description === 'string' ? raw.description.slice(0, 500) : null,
    html_url: safeHtml,
    stargazers_count: stars,
    forks_count: Math.max(0, Number(raw.forks_count) || 0),
    open_issues_count: Math.max(0, Number(raw.open_issues_count) || 0),
    watchers_count: Math.max(0, Number(raw.watchers_count) || stars),
    language: typeof raw.language === 'string' ? raw.language : null,
    topics,
    updated_at: typeof raw.updated_at === 'string' ? raw.updated_at : nowIso,
    created_at: typeof raw.created_at === 'string' ? raw.created_at : nowIso,
    pushed_at: typeof raw.pushed_at === 'string' ? raw.pushed_at : (typeof raw.updated_at === 'string' ? raw.updated_at : nowIso),
    clone_url: sanitizeSafeUrl(raw.clone_url, `https://github.com/${fullName}.git`),
    default_branch: typeof raw.default_branch === 'string' && raw.default_branch.trim() ? raw.default_branch.trim() : 'main',
    owner: {
      login: ownerLogin,
      avatar_url: safeAvatar,
      html_url: sanitizeSafeUrl(raw.owner?.html_url, `https://github.com/${encodeURIComponent(ownerLogin)}`),
    },
    license:
      raw.license && typeof raw.license === 'object'
        ? {
            key: String(raw.license.key || ''),
            name: String(raw.license.name || ''),
            spdx_id: String(raw.license.spdx_id || 'OSS'),
          }
        : null,
    has_apks:
      Boolean(raw.has_apks) ||
      topics.some((t: string) => /android|apk/i.test(t)),
  };
}

/** Extracts and strictly validates a GitHub Gist ID from a room code, Gist URL, or plain ID. */
export function parseSharedRoomCode(rawInput: string): string | null {
  const trimmed = (rawInput || '').trim();
  if (!trimmed) return null;

  const withoutPrefix = trimmed.replace(/^ogv-room:v\d+:/i, '').trim();
  if (GIST_ID_RE.test(withoutPrefix)) {
    return withoutPrefix;
  }

  try {
    const url = new URL(withoutPrefix);
    const host = url.hostname.toLowerCase();
    if (host !== 'gist.github.com' && host !== 'api.github.com') return null;
    const segments = url.pathname.split('/').filter(Boolean);
    const candidate = segments[segments.length - 1] || '';
    return GIST_ID_RE.test(candidate) ? candidate : null;
  } catch {
    return null;
  }
}

export function formatSharedRoomCode(gistId: string): string {
  return `ogv-room:v1:${gistId}`;
}

/** Validates an owner/repo slug or https://github.com/owner/repo link cleanly. */
export function parseRepoFullName(rawInput: string): string | null {
  let candidate = (rawInput || '').trim().replace(/\.git$/i, '');
  if (!candidate) return null;

  if (/^https?:\/\//i.test(candidate)) {
    try {
      const url = new URL(candidate);
      if (url.hostname.toLowerCase() !== 'github.com') return null;
      const parts = url.pathname.split('/').filter(Boolean);
      if (parts.length < 2) return null;
      candidate = `${parts[0]}/${parts[1]}`;
    } catch {
      return null;
    }
  }

  if (!REPO_NAME_RE.test(candidate) || candidate.includes('..')) return null;
  return candidate;
}

function sanitizeRoomItems(rawItems: unknown, fallbackAuthor: string): SharedRoomRepoItem[] {
  if (!Array.isArray(rawItems)) return [];
  const seen = new Map<string, SharedRoomRepoItem>();
  for (const entry of rawItems) {
    if (!entry || typeof entry !== 'object') continue;
    const cleanRepo = sanitizeSharedRepo((entry as any).repo || entry);
    if (!cleanRepo) continue;
    const key = cleanRepo.full_name.toLowerCase();
    const note = typeof (entry as any).note === 'string' ? (entry as any).note.trim().slice(0, 280) : '';
    seen.set(key, {
      repo: cleanRepo,
      addedBy:
        typeof (entry as any).addedBy === 'string' && (entry as any).addedBy.trim()
          ? (entry as any).addedBy.trim().slice(0, 60)
          : fallbackAuthor,
      addedAt:
        typeof (entry as any).addedAt === 'string' && (entry as any).addedAt.trim()
          ? (entry as any).addedAt
          : cleanRepo.updated_at,
      note: note || undefined,
    });
  }
  return Array.from(seen.values());
}

function sanitizeRoom(raw: any): SharedVaultRoom | null {
  if (!raw || typeof raw !== 'object' || typeof raw.id !== 'string') return null;
  const myLabel = typeof raw.myLabel === 'string' && raw.myLabel.trim() ? raw.myLabel.trim() : 'You';
  const friendLabel =
    typeof raw.friendLabel === 'string' && raw.friendLabel.trim() ? raw.friendLabel.trim() : 'Friend';
  return {
    id: raw.id,
    roomName: typeof raw.roomName === 'string' && raw.roomName.trim() ? raw.roomName.trim().slice(0, 60) : 'Shared Watch Room',
    myGistId: typeof raw.myGistId === 'string' && GIST_ID_RE.test(raw.myGistId) ? raw.myGistId : undefined,
    myLabel,
    myItems: sanitizeRoomItems(raw.myItems, myLabel),
    friendGistId: typeof raw.friendGistId === 'string' && GIST_ID_RE.test(raw.friendGistId) ? raw.friendGistId : undefined,
    friendLabel,
    friendItems: sanitizeRoomItems(raw.friendItems, friendLabel),
    lastSyncedAt: typeof raw.lastSyncedAt === 'string' ? raw.lastSyncedAt : undefined,
    createdAt: typeof raw.createdAt === 'string' ? raw.createdAt : new Date().toISOString(),
  };
}

export function getSharedRooms(): SharedVaultRoom[] {
  try {
    const raw = localStorage.getItem(SHARED_ROOMS_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed.map(sanitizeRoom).filter((r): r is SharedVaultRoom => Boolean(r));
  } catch {
    return [];
  }
}

export function saveSharedRooms(rooms: SharedVaultRoom[]): void {
  try {
    localStorage.setItem(SHARED_ROOMS_STORAGE_KEY, JSON.stringify(rooms));
  } catch {}
}

export function upsertSharedRoom(room: SharedVaultRoom): SharedVaultRoom[] {
  const rooms = getSharedRooms();
  const idx = rooms.findIndex((r) => r.id === room.id);
  const next = idx >= 0 ? rooms.map((r, i) => (i === idx ? room : r)) : [room, ...rooms];
  saveSharedRooms(next);
  return next;
}

export function deleteSharedRoomLocal(roomId: string): SharedVaultRoom[] {
  const next = getSharedRooms().filter((r) => r.id !== roomId);
  saveSharedRooms(next);
  return next;
}

/** Merges your watchlist and your friend's watchlist by canonical owner/repo key. */
export function mergeSharedRoomItems(room: SharedVaultRoom): MergedSharedRepo[] {
  const map = new Map<string, MergedSharedRepo>();

  for (const item of room.myItems) {
    const key = item.repo.full_name.toLowerCase();
    map.set(key, {
      key,
      repo: item.repo,
      inMine: true,
      inFriend: false,
      status: 'mine',
      myItem: item,
      latestAddedAt: item.addedAt,
    });
  }

  for (const item of room.friendItems) {
    const key = item.repo.full_name.toLowerCase();
    const existing = map.get(key);
    if (existing) {
      const fresherRepo =
        (item.repo.stargazers_count || 0) > (existing.repo.stargazers_count || 0) ? item.repo : existing.repo;
      const latestAddedAt =
        new Date(item.addedAt).getTime() > new Date(existing.latestAddedAt).getTime()
          ? item.addedAt
          : existing.latestAddedAt;
      map.set(key, {
        ...existing,
        repo: fresherRepo,
        inFriend: true,
        status: 'both',
        friendItem: item,
        latestAddedAt,
      });
    } else {
      map.set(key, {
        key,
        repo: item.repo,
        inMine: false,
        inFriend: true,
        status: 'friend',
        friendItem: item,
        latestAddedAt: item.addedAt,
      });
    }
  }

  return Array.from(map.values()).sort(
    (a, b) => new Date(b.latestAddedAt || 0).getTime() - new Date(a.latestAddedAt || 0).getTime()
  );
}

async function requestGistApi(url: string, options: RequestInit, token: string): Promise<Response> {
  const clean = sanitizeToken(token);
  if (clean) {
    return fetchGistWithFallback(url, options, clean);
  }
  return fetch(url, {
    ...options,
    headers: {
      Accept: 'application/vnd.github.v3+json',
      ...(options.headers || {}),
    },
  });
}

export async function fetchCurrentGitHubLogin(token: string): Promise<string> {
  if (cachedViewerLogin) return cachedViewerLogin;
  const clean = sanitizeToken(token);
  if (!clean) return 'You';
  try {
    const res = await fetchGistWithFallback('https://api.github.com/user', { method: 'GET' }, clean);
    if (res.ok) {
      const data = await res.json();
      if (typeof data?.login === 'string' && data.login.trim()) {
        cachedViewerLogin = data.login.trim();
        return cachedViewerLogin;
      }
    }
  } catch {}
  return 'You';
}

function buildPayload(room: SharedVaultRoom, ownerLogin: string): SharedRoomPayload {
  return {
    schema: ROOM_SCHEMA,
    roomName: room.roomName,
    ownerLogin,
    updatedAt: new Date().toISOString(),
    items: room.myItems,
    partnerGistId: room.friendGistId,
    partnerLabel: room.friendLabel,
  };
}

function validateGistWriteToken(token: string): string | null {
  const clean = sanitizeToken(token);
  if (!clean) {
    return 'Connect your GitHub account first to publish your Shared Room code.';
  }
  if (clean.startsWith('github_pat_')) {
    return 'Fine-grained tokens (github_pat_) cannot write GitHub Gists. Use GitHub sign-in or a classic PAT (ghp_) with "gist" scope.';
  }
  return null;
}

/** Pulls and parses a Secret Gist shared room payload by validated Gist ID. */
export async function pullGistRoomPayload(
  gistId: string,
  token: string = ''
): Promise<{ ok: boolean; payload?: SharedRoomPayload; ownerLogin?: string; error?: string }> {
  if (!GIST_ID_RE.test(gistId)) {
    return { ok: false, error: 'Invalid Shared Room code or Gist ID.' };
  }
  try {
    const res = await requestGistApi(`https://api.github.com/gists/${gistId}`, { method: 'GET' }, token);
    if (!res.ok) {
      if (res.status === 404) return { ok: false, error: 'Room code not found on GitHub (it may have been deleted).' };
      if (res.status === 403 || res.status === 429) {
        return { ok: false, error: 'GitHub rate limit reached. Sign in with GitHub for higher limits.' };
      }
      return { ok: false, error: `GitHub returned HTTP ${res.status}` };
    }

    const gist = await res.json();
    const ownerLogin = typeof gist?.owner?.login === 'string' ? gist.owner.login : 'Friend';
    const file =
      gist?.files?.[SHARED_ROOM_GIST_FILENAME] ||
      Object.values(gist?.files || {}).find((f: any) => f?.filename?.endsWith('.json'));

    if (!file) {
      return { ok: false, error: 'This Gist does not contain a OneGitVault Shared Watch Room.' };
    }

    let rawText = typeof (file as any).content === 'string' ? (file as any).content : '';
    if (!rawText && typeof (file as any).raw_url === 'string') {
      const rawRes = await requestGistApi((file as any).raw_url, { method: 'GET' }, token);
      if (rawRes.ok) rawText = await rawRes.text();
    }
    if (!rawText) {
      return { ok: false, error: 'Shared Room file is empty.' };
    }

    const parsed = JSON.parse(rawText);
    const items = sanitizeRoomItems(parsed?.items || (Array.isArray(parsed) ? parsed : []), ownerLogin);
    const payload: SharedRoomPayload = {
      schema: ROOM_SCHEMA,
      roomName:
        typeof parsed?.roomName === 'string' && parsed.roomName.trim()
          ? parsed.roomName.trim().slice(0, 60)
          : 'Shared Watch Room',
      ownerLogin:
        typeof parsed?.ownerLogin === 'string' && parsed.ownerLogin.trim()
          ? parsed.ownerLogin.trim()
          : ownerLogin,
      updatedAt: typeof parsed?.updatedAt === 'string' ? parsed.updatedAt : new Date().toISOString(),
      items,
      partnerGistId:
        typeof parsed?.partnerGistId === 'string' && GIST_ID_RE.test(parsed.partnerGistId)
          ? parsed.partnerGistId
          : undefined,
      partnerLabel: typeof parsed?.partnerLabel === 'string' ? parsed.partnerLabel : undefined,
    };

    return { ok: true, payload, ownerLogin: payload.ownerLogin };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error reading shared room.' };
  }
}

/** Pushes the local user's half of the room to their Secret Gist (creating if needed). */
export async function pushMyRoomHalf(room: SharedVaultRoom, token: string): Promise<SharedSyncResult> {
  const tokenError = validateGistWriteToken(token);
  if (tokenError) {
    upsertSharedRoom(room);
    return { ok: false, room, message: tokenError, warning: tokenError };
  }

  const clean = sanitizeToken(token);
  const viewer = room.myLabel && room.myLabel !== 'You' ? room.myLabel : await fetchCurrentGitHubLogin(clean);
  const nextRoom: SharedVaultRoom = { ...room, myLabel: viewer };
  const bodyObj = {
    description: `Shared Watch Room — ${nextRoom.roomName} (OGV-Collab)`,
    public: false,
    files: {
      [SHARED_ROOM_GIST_FILENAME]: {
        content: JSON.stringify(buildPayload(nextRoom, viewer), null, 2),
      },
    },
  };

  try {
    if (nextRoom.myGistId) {
      const patchRes = await fetchGistWithFallback(
        `https://api.github.com/gists/${nextRoom.myGistId}`,
        { method: 'PATCH', body: JSON.stringify(bodyObj) },
        clean
      );
      if (patchRes.ok) {
        const updated: SharedVaultRoom = {
          ...nextRoom,
          lastSyncedAt: new Date().toISOString(),
        };
        upsertSharedRoom(updated);
        return {
          ok: true,
          room: updated,
          message: `Published ${updated.myItems.length} repos to your Shared Room Gist.`,
          shareCode: formatSharedRoomCode(updated.myGistId!),
        };
      }
      if (patchRes.status !== 404) {
        upsertSharedRoom(nextRoom);
        return { ok: false, room: nextRoom, message: `GitHub Gist update failed (HTTP ${patchRes.status}).` };
      }
    }

    const createRes = await fetchGistWithFallback(
      'https://api.github.com/gists',
      { method: 'POST', body: JSON.stringify(bodyObj) },
      clean
    );
    if (!createRes.ok) {
      upsertSharedRoom(nextRoom);
      return {
        ok: false,
        room: nextRoom,
        message: `Could not create Shared Room Gist (HTTP ${createRes.status}). Check "gist" token scope.`,
      };
    }

    const created = await createRes.json();
    const updated: SharedVaultRoom = {
      ...nextRoom,
      myGistId: String(created.id),
      lastSyncedAt: new Date().toISOString(),
    };
    upsertSharedRoom(updated);
    return {
      ok: true,
      room: updated,
      message: 'Created unlisted Secret Gist room! Share your code with a friend.',
      shareCode: formatSharedRoomCode(updated.myGistId!),
    };
  } catch (err: any) {
    upsertSharedRoom(nextRoom);
    return { ok: false, room: nextRoom, message: err?.message || 'Network error saving Shared Room.' };
  }
}

/** Creates a brand-new Shared Watch Room and publishes an initial Secret Gist. */
export async function createSharedRoom(
  roomName: string,
  token: string,
  initialItems: SharedRoomRepoItem[] = []
): Promise<SharedSyncResult> {
  const cleanName = roomName.trim().slice(0, 60) || 'Friends Watch Room';
  const baseRoom: SharedVaultRoom = {
    id: `room_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    roomName: cleanName,
    myLabel: 'You',
    myItems: initialItems,
    friendLabel: 'Friend (Pending)',
    friendItems: [],
    createdAt: new Date().toISOString(),
  };
  return pushMyRoomHalf(baseRoom, token);
}

/** Joins a friend's room code and optionally creates your own reply Gist immediately if signed in. */
export async function joinFriendSharedRoom(
  codeInput: string,
  customName: string = '',
  myToken: string = ''
): Promise<SharedSyncResult> {
  const friendGistId = parseSharedRoomCode(codeInput);
  if (!friendGistId) {
    const empty: SharedVaultRoom = {
      id: 'invalid',
      roomName: 'Invalid',
      myLabel: 'You',
      myItems: [],
      friendLabel: 'Friend',
      friendItems: [],
      createdAt: new Date().toISOString(),
    };
    return { ok: false, room: empty, message: 'Enter a valid Shared Room code (ogv-room:v1:...) or Gist URL.' };
  }

  const pulled = await pullGistRoomPayload(friendGistId, myToken);
  if (!pulled.ok || !pulled.payload) {
    const empty: SharedVaultRoom = {
      id: 'failed',
      roomName: 'Failed',
      myLabel: 'You',
      myItems: [],
      friendLabel: 'Friend',
      friendItems: [],
      createdAt: new Date().toISOString(),
    };
    return { ok: false, room: empty, message: pulled.error || 'Could not load friend room.' };
  }

  const existing = getSharedRooms().find((r) => r.friendGistId === friendGistId);
  const friendName = pulled.ownerLogin || pulled.payload.ownerLogin || 'Friend';
  const baseRoom: SharedVaultRoom = existing
    ? {
        ...existing,
        friendLabel: friendName,
        friendItems: pulled.payload.items,
        lastSyncedAt: new Date().toISOString(),
      }
    : {
        id: `room_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
        roomName: customName.trim().slice(0, 60) || pulled.payload.roomName || `${friendName}'s Watch Room`,
        myLabel: 'You',
        myItems: [],
        friendGistId,
        friendLabel: friendName,
        friendItems: pulled.payload.items,
        lastSyncedAt: new Date().toISOString(),
        createdAt: new Date().toISOString(),
      };

  const tokenErr = validateGistWriteToken(myToken);
  if (!tokenErr && !baseRoom.myGistId) {
    return pushMyRoomHalf(baseRoom, myToken);
  }

  upsertSharedRoom(baseRoom);
  return {
    ok: true,
    room: baseRoom,
    message: `Joined ${friendName}'s room (${pulled.payload.items.length} repos).`,
    warning: tokenErr ? 'Read-only mode: sign in with GitHub (gist scope) to generate your reply code and add repos.' : undefined,
  };
}

/** Links or replaces the friend's paired Gist code on an existing Shared Room. */
export async function linkFriendCodeToRoom(
  room: SharedVaultRoom,
  codeInput: string,
  myToken: string = ''
): Promise<SharedSyncResult> {
  const friendGistId = parseSharedRoomCode(codeInput);
  if (!friendGistId) {
    return { ok: false, room, message: 'Invalid friend code or Gist URL.' };
  }
  if (room.myGistId && friendGistId === room.myGistId) {
    return { ok: false, room, message: 'That is your own Room Code — ask your friend for their Room Code.' };
  }

  const pulled = await pullGistRoomPayload(friendGistId, myToken);
  if (!pulled.ok || !pulled.payload) {
    return { ok: false, room, message: pulled.error || 'Could not pull friend room.' };
  }

  const updated: SharedVaultRoom = {
    ...room,
    friendGistId,
    friendLabel: pulled.ownerLogin || pulled.payload.ownerLogin || 'Friend',
    friendItems: pulled.payload.items,
    lastSyncedAt: new Date().toISOString(),
  };

  if (!validateGistWriteToken(myToken) && updated.myGistId) {
    return pushMyRoomHalf(updated, myToken);
  }
  upsertSharedRoom(updated);
  return {
    ok: true,
    room: updated,
    message: `Paired with @${updated.friendLabel} (${updated.friendItems.length} repos loaded)!`,
  };
}

/** Syncs both halves of a room (pushes yours if writable, pulls friend's Gist updates). */
export async function syncSharedRoom(room: SharedVaultRoom, token: string = ''): Promise<SharedSyncResult> {
  let working = { ...room };
  const warnings: string[] = [];

  if (working.myGistId && !validateGistWriteToken(token)) {
    const pushRes = await pushMyRoomHalf(working, token);
    working = pushRes.room;
    if (!pushRes.ok) warnings.push(pushRes.message);
  }

  if (working.friendGistId) {
    const friendPull = await pullGistRoomPayload(working.friendGistId, token);
    if (friendPull.ok && friendPull.payload) {
      working = {
        ...working,
        friendLabel: friendPull.ownerLogin || friendPull.payload.ownerLogin || working.friendLabel,
        friendItems: friendPull.payload.items,
        lastSyncedAt: new Date().toISOString(),
      };
    } else if (friendPull.error) {
      warnings.push(friendPull.error);
    }
  }

  upsertSharedRoom(working);
  return {
    ok: warnings.length === 0,
    room: working,
    message:
      warnings.length === 0
        ? `Synced ${working.roomName} (${working.myItems.length} yours, ${working.friendItems.length} friend's).`
        : warnings[0],
  };
}

async function mutateMyItemsAndSync(
  room: SharedVaultRoom,
  nextMyItems: SharedRoomRepoItem[],
  token: string,
  localSummary: string
): Promise<SharedSyncResult> {
  const updatedRoom: SharedVaultRoom = { ...room, myItems: nextMyItems };
  upsertSharedRoom(updatedRoom);
  if (!validateGistWriteToken(token)) {
    return pushMyRoomHalf(updatedRoom, token);
  }
  return {
    ok: true,
    room: updatedRoom,
    message: `${localSummary} (Saved locally — connect GitHub token with gist scope to publish to friend.)`,
  };
}

export async function addRepoToRoom(
  room: SharedVaultRoom,
  repo: Repository,
  note: string,
  token: string
): Promise<SharedSyncResult> {
  const cleanRepo = sanitizeSharedRepo(repo);
  if (!cleanRepo) {
    return { ok: false, room, message: 'Invalid repository data.' };
  }
  const key = cleanRepo.full_name.toLowerCase();
  const cleanNote = note.trim().slice(0, 280);
  const existingIdx = room.myItems.findIndex((i) => i.repo.full_name.toLowerCase() === key);
  const nextEntry: SharedRoomRepoItem = {
    repo: cleanRepo,
    addedBy: room.myLabel || 'You',
    addedAt: new Date().toISOString(),
    note: cleanNote || (existingIdx >= 0 ? room.myItems[existingIdx].note : undefined),
  };
  const nextItems =
    existingIdx >= 0
      ? room.myItems.map((it, idx) => (idx === existingIdx ? nextEntry : it))
      : [nextEntry, ...room.myItems];

  return mutateMyItemsAndSync(room, nextItems, token, `Added ${cleanRepo.full_name} to ${room.roomName}.`);
}

export async function removeRepoFromRoom(
  room: SharedVaultRoom,
  fullName: string,
  token: string
): Promise<SharedSyncResult> {
  const key = fullName.toLowerCase();
  const nextItems = room.myItems.filter((i) => i.repo.full_name.toLowerCase() !== key);
  return mutateMyItemsAndSync(room, nextItems, token, `Removed ${fullName} from your half.`);
}

export async function updateRepoNoteInRoom(
  room: SharedVaultRoom,
  fullName: string,
  note: string,
  token: string
): Promise<SharedSyncResult> {
  const key = fullName.toLowerCase();
  const cleanNote = note.trim().slice(0, 280);
  const nextItems = room.myItems.map((i) =>
    i.repo.full_name.toLowerCase() === key ? { ...i, note: cleanNote || undefined } : i
  );
  return mutateMyItemsAndSync(room, nextItems, token, `Updated note on ${fullName}.`);
}

/** Validates and fetches live metadata for owner/repo before adding to a Shared Room. */
export async function lookupRepoForSharedRoom(
  input: string
): Promise<{ ok: boolean; repo?: Repository; error?: string }> {
  const fullName = parseRepoFullName(input);
  if (!fullName) {
    return { ok: false, error: 'Enter owner/repo (e.g. ollama/ollama) or a github.com repository URL.' };
  }
  const [owner, repoName] = fullName.split('/');
  try {
    const url = `https://api.github.com/repos/${encodeURIComponent(owner)}/${encodeURIComponent(repoName)}`;
    const res = await fetchGitHubWithAuthFallback(url);
    if (!res.ok) {
      if (res.status === 404) return { ok: false, error: `Repository "${fullName}" was not found on GitHub.` };
      return { ok: false, error: `GitHub API returned HTTP ${res.status}.` };
    }
    const raw = await res.json();
    const clean = sanitizeSharedRepo(raw);
    if (!clean) return { ok: false, error: 'Received invalid repository metadata.' };
    return { ok: true, repo: clean };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error fetching repository.' };
  }
}

/** Restores any Shared Watch Rooms owned by the signed-in user across devices (Desktop <-> Android). */
export async function discoverMySharedRoomsFromGists(
  token: string
): Promise<{ rooms: SharedVaultRoom[]; addedCount: number; error?: string }> {
  const clean = sanitizeToken(token);
  if (!clean) {
    return { rooms: getSharedRooms(), addedCount: 0, error: 'Sign in with GitHub first.' };
  }
  try {
    const res = await fetchGistWithFallback('https://api.github.com/gists?per_page=100', { method: 'GET' }, clean);
    if (!res.ok) {
      return { rooms: getSharedRooms(), addedCount: 0, error: `GitHub returned HTTP ${res.status}.` };
    }
    const gists: any[] = await res.json();
    const sharedGists = (gists || []).filter((g) => Boolean(g?.files?.[SHARED_ROOM_GIST_FILENAME]));
    const existing = getSharedRooms();
    let addedCount = 0;

    for (const g of sharedGists) {
      const gid = String(g.id || '');
      if (!GIST_ID_RE.test(gid)) continue;
      if (existing.some((r) => r.myGistId === gid)) continue;

      const pulled = await pullGistRoomPayload(gid, clean);
      if (!pulled.ok || !pulled.payload) continue;

      const restored: SharedVaultRoom = {
        id: `room_${gid.slice(0, 10)}_${Date.now()}`,
        roomName: pulled.payload.roomName,
        myGistId: gid,
        myLabel: pulled.payload.ownerLogin || 'You',
        myItems: pulled.payload.items,
        friendGistId: pulled.payload.partnerGistId,
        friendLabel: pulled.payload.partnerLabel || 'Friend',
        friendItems: [],
        lastSyncedAt: new Date().toISOString(),
        createdAt: new Date().toISOString(),
      };
      if (restored.friendGistId) {
        const partnerPull = await pullGistRoomPayload(restored.friendGistId, clean);
        if (partnerPull.ok && partnerPull.payload) {
          restored.friendLabel = partnerPull.ownerLogin || partnerPull.payload.ownerLogin || restored.friendLabel;
          restored.friendItems = partnerPull.payload.items;
        }
      }
      existing.unshift(restored);
      addedCount++;
    }

    saveSharedRooms(existing);
    return { rooms: existing, addedCount };
  } catch (err: any) {
    return { rooms: getSharedRooms(), addedCount: 0, error: err?.message || 'Failed to restore rooms from GitHub.' };
  }
}
