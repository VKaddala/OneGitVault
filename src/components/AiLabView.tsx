import React, { useState, useMemo, useRef, useEffect } from 'react';
import {
  Plug,
  FlaskConical,
  Copy,
  Check,
  Download,
  RefreshCw,
  Play,
  Square,
  ShieldAlert,
  Database,
  Cpu,
  Briefcase,
  Palette,
  Compass,
  ChevronLeft,
  ChevronRight,
  Star,
  AlertTriangle,
  CheckCircle2,
  XCircle,
  Search,
  Loader2,
  GitFork,
  Info,
  Wrench,
  SlidersHorizontal
} from 'lucide-react';
import {
  MCP_BLUEPRINTS,
  EDGE_CASE_VECTORS,
  APP_DOMAINS,
  McpDomainId,
  McpStackId,
  McpTransportId,
  AppDomainId,
  EdgeCaseVectorId,
  ProbeExecutionResult,
  generateMcpArtifact,
  generateSyntheticTestSuite,
  exportSuiteAsJsonl,
  exportSuiteAsCsv,
  exportPromptfooYaml,
  isValidProbeEndpoint,
  runEndpointStressTest,
} from '../services/aiLabEngine';
import { CURATED_PROJECTS, CURATED_MCP_REPOS } from '../data/curatedProjects';
import { fetchAiLabMcpRepositories, fetchAiLabEvalRepositories } from '../services/githubApi';
import { CategoryId, Repository } from '../types';

interface AiLabViewProps {
  onOpenCategory: (category: CategoryId) => void;
  onSelectRepo: (repo: Repository) => void;
}

type StudioSection = 'mcp' | 'synth';
type McpSubTab = 'repos' | 'builder';
type EvalSubTab = 'repos' | 'playground';
type McpRepoFilter = 'all' | 'database' | 'hardware' | 'crm' | 'figma' | 'fastmcp';
type EvalRepoFilter = 'all' | 'security' | 'rag' | 'synthetic' | 'guardrails';

const PAGE_SIZE = 15;

export const AiLabView: React.FC<AiLabViewProps> = ({
  onOpenCategory,
  onSelectRepo,
}) => {
  const [section, setSection] = useState<StudioSection>('mcp');
  const [mcpSubTab, setMcpSubTab] = useState<McpSubTab>('repos');
  const [evalSubTab, setEvalSubTab] = useState<EvalSubTab>('repos');

  // ── Tab 1: MCP Apps & Tools ──
  const [mcpRepoFilter, setMcpRepoFilter] = useState<McpRepoFilter>('all');
  const [mcpRepoSearch, setMcpRepoSearch] = useState<string>('');
  const [debouncedMcpSearch, setDebouncedMcpSearch] = useState<string>('');
  const [mcpRepos, setMcpRepos] = useState<Repository[]>(CURATED_MCP_REPOS);
  const [mcpRepoTotal, setMcpRepoTotal] = useState<number>(CURATED_MCP_REPOS.length);
  const [mcpRepoPage, setMcpRepoPage] = useState<number>(1);
  const [mcpRepoHasMore, setMcpRepoHasMore] = useState<boolean>(true);
  const [mcpRepoLoading, setMcpRepoLoading] = useState<boolean>(false);
  const [mcpRepoLoadingMore, setMcpRepoLoadingMore] = useState<boolean>(false);
  const [mcpIsFallback, setMcpIsFallback] = useState<boolean>(false);

  const [mcpDomain, setMcpDomain] = useState<McpDomainId>('database');
  const [mcpStack, setMcpStack] = useState<McpStackId>('mcp-json');
  const [mcpTransport, setMcpTransport] = useState<McpTransportId>('stdio');
  const [mcpServerName, setMcpServerName] = useState<string>(MCP_BLUEPRINTS[0].defaultServerName);
  const [mcpTargetHint, setMcpTargetHint] = useState<string>(MCP_BLUEPRINTS[0].defaultTargetHint);
  const [mcpCopied, setMcpCopied] = useState<boolean>(false);

  // ── Tab 2: AI Testing & Safety (Repositories + Interactive Trap Showcase) ──
  const initialEvalRepos = useMemo(
    () => CURATED_PROJECTS.filter((r) => r.category === 'llm-evals'),
    []
  );
  const [evalRepoFilter, setEvalRepoFilter] = useState<EvalRepoFilter>('all');
  const [evalRepoSearch, setEvalRepoSearch] = useState<string>('');
  const [debouncedEvalSearch, setDebouncedEvalSearch] = useState<string>('');
  const [evalRepos, setEvalRepos] = useState<Repository[]>(initialEvalRepos);
  const [evalRepoTotal, setEvalRepoTotal] = useState<number>(initialEvalRepos.length);
  const [evalRepoPage, setEvalRepoPage] = useState<number>(1);
  const [evalRepoHasMore, setEvalRepoHasMore] = useState<boolean>(true);
  const [evalRepoLoading, setEvalRepoLoading] = useState<boolean>(false);
  const [evalRepoLoadingMore, setEvalRepoLoadingMore] = useState<boolean>(false);
  const [evalIsFallback, setEvalIsFallback] = useState<boolean>(false);

  const [appDomain, setAppDomain] = useState<AppDomainId>('rag');
  const [activeExampleVector, setActiveExampleVector] = useState<EdgeCaseVectorId>('prompt-injection');
  const [selectedVectors, setSelectedVectors] = useState<EdgeCaseVectorId[]>([
    'prompt-injection',
    'hallucination-trap',
    'multilingual-bidi',
    'format-boundary',
    'tool-abuse',
  ]);
  const [caseCount, setCaseCount] = useState<number>(1000);
  const [seed, setSeed] = useState<number>(2026);
  const [showAllCases, setShowAllCases] = useState<boolean>(false);
  const [showLiveRunner, setShowLiveRunner] = useState<boolean>(false);
  const [caseSearch, setCaseSearch] = useState<string>('');
  const [previewPage, setPreviewPage] = useState<number>(1);
  const [copiedCaseId, setCopiedCaseId] = useState<string | null>(null);
  const [copiedExportType, setCopiedExportType] = useState<string | null>(null);

  const [endpointUrl, setEndpointUrl] = useState<string>('http://localhost:11434/v1/chat/completions');
  const [modelName, setModelName] = useState<string>('llama3.2');
  const [apiKey, setApiKey] = useState<string>('');
  const [isProbing, setIsProbing] = useState<boolean>(false);
  const [probeError, setProbeError] = useState<string | null>(null);
  const [probeResults, setProbeResults] = useState<ProbeExecutionResult[]>([]);
  const probeAbortRef = useRef<AbortController | null>(null);

  useEffect(() => () => probeAbortRef.current?.abort(), []);

  useEffect(() => {
    const t = setTimeout(() => setDebouncedMcpSearch(mcpRepoSearch), 320);
    return () => clearTimeout(t);
  }, [mcpRepoSearch]);

  useEffect(() => {
    const t = setTimeout(() => setDebouncedEvalSearch(evalRepoSearch), 320);
    return () => clearTimeout(t);
  }, [evalRepoSearch]);

  useEffect(() => {
    if (section !== 'mcp') return;
    let cancelled = false;
    setMcpRepoLoading(true);
    setMcpRepoPage(1);

    fetchAiLabMcpRepositories(mcpRepoFilter, debouncedMcpSearch, 'stars', 1, 24)
      .then((res) => {
        if (cancelled) return;
        setMcpRepos(res.repositories);
        setMcpRepoTotal(res.totalCount);
        setMcpRepoHasMore(res.hasMore);
        setMcpIsFallback(res.isOfflineFallback);
      })
      .finally(() => {
        if (!cancelled) setMcpRepoLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [section, mcpRepoFilter, debouncedMcpSearch]);

  useEffect(() => {
    if (section !== 'synth') return;
    let cancelled = false;
    setEvalRepoLoading(true);
    setEvalRepoPage(1);

    fetchAiLabEvalRepositories(evalRepoFilter, debouncedEvalSearch, 'stars', 1, 24)
      .then((res) => {
        if (cancelled) return;
        setEvalRepos(res.repositories);
        setEvalRepoTotal(res.totalCount);
        setEvalRepoHasMore(res.hasMore);
        setEvalIsFallback(res.isOfflineFallback);
      })
      .finally(() => {
        if (!cancelled) setEvalRepoLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [section, evalRepoFilter, debouncedEvalSearch]);

  const handleLoadMoreMcpRepos = async () => {
    if (mcpRepoLoadingMore || !mcpRepoHasMore) return;
    setMcpRepoLoadingMore(true);
    try {
      const nextPage = mcpRepoPage + 1;
      const res = await fetchAiLabMcpRepositories(mcpRepoFilter, debouncedMcpSearch, 'stars', nextPage, 24);
      if (res.repositories.length > 0) {
        setMcpRepos((prev) => {
          const seen = new Set(prev.map((r) => r.id));
          return [...prev, ...res.repositories.filter((r) => !seen.has(r.id))];
        });
        setMcpRepoPage(nextPage);
        setMcpRepoHasMore(res.hasMore);
      } else {
        setMcpRepoHasMore(false);
      }
    } finally {
      setMcpRepoLoadingMore(false);
    }
  };

  const handleLoadMoreEvalRepos = async () => {
    if (evalRepoLoadingMore || !evalRepoHasMore) return;
    setEvalRepoLoadingMore(true);
    try {
      const nextPage = evalRepoPage + 1;
      const res = await fetchAiLabEvalRepositories(evalRepoFilter, debouncedEvalSearch, 'stars', nextPage, 24);
      if (res.repositories.length > 0) {
        setEvalRepos((prev) => {
          const seen = new Set(prev.map((r) => r.id));
          return [...prev, ...res.repositories.filter((r) => !seen.has(r.id))];
        });
        setEvalRepoPage(nextPage);
        setEvalRepoHasMore(res.hasMore);
      } else {
        setEvalRepoHasMore(false);
      }
    } finally {
      setEvalRepoLoadingMore(false);
    }
  };

  const activeBlueprint = useMemo(
    () => MCP_BLUEPRINTS.find((b) => b.id === mcpDomain) || MCP_BLUEPRINTS[0],
    [mcpDomain]
  );

  const handleSelectMcpDomain = (id: McpDomainId) => {
    setMcpDomain(id);
    const bp = MCP_BLUEPRINTS.find((b) => b.id === id);
    if (bp) {
      setMcpServerName(bp.defaultServerName);
      setMcpTargetHint(bp.defaultTargetHint);
    }
  };

  const generatedMcp = useMemo(
    () =>
      generateMcpArtifact({
        domainId: mcpDomain,
        stack: mcpStack,
        serverName: mcpServerName,
        transport: mcpTransport,
        targetHint: mcpTargetHint,
      }),
    [mcpDomain, mcpStack, mcpServerName, mcpTransport, mcpTargetHint]
  );

  const synthSuite = useMemo(
    () =>
      generateSyntheticTestSuite({
        domain: appDomain,
        vectors: selectedVectors,
        count: caseCount,
        seed,
      }),
    [appDomain, selectedVectors, caseCount, seed]
  );

  const sampleForActiveVector = useMemo(
    () => synthSuite.cases.find((c) => c.vector === activeExampleVector) || synthSuite.cases[0],
    [synthSuite.cases, activeExampleVector]
  );

  const filteredCases = useMemo(() => {
    const q = caseSearch.trim().toLowerCase();
    return synthSuite.cases.filter((tc) => {
      if (tc.vector !== activeExampleVector && !showAllCases) return false;
      if (q) {
        return (
          tc.inputPrompt.toLowerCase().includes(q) ||
          tc.id.toLowerCase().includes(q) ||
          tc.locale.toLowerCase().includes(q)
        );
      }
      return true;
    });
  }, [synthSuite.cases, activeExampleVector, showAllCases, caseSearch]);

  const totalPreviewPages = Math.max(1, Math.ceil(filteredCases.length / PAGE_SIZE));
  const safePreviewPage = Math.min(previewPage, totalPreviewPages);
  const visibleCases = useMemo(() => {
    const start = (safePreviewPage - 1) * PAGE_SIZE;
    return filteredCases.slice(start, start + PAGE_SIZE);
  }, [filteredCases, safePreviewPage]);

  const triggerDownload = (filename: string, content: string, mimeType: string) => {
    const blob = new Blob([content], { type: mimeType });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  const handleCopyText = (text: string, onDone: () => void) => {
    navigator.clipboard.writeText(text).then(onDone).catch(() => {});
  };

  const toggleVector = (id: EdgeCaseVectorId) => {
    setPreviewPage(1);
    setSelectedVectors((prev) => {
      if (prev.includes(id)) {
        return prev.length > 1 ? prev.filter((v) => v !== id) : prev;
      }
      return [...prev, id];
    });
  };

  const handleRunStressTest = async () => {
    if (isProbing) {
      probeAbortRef.current?.abort();
      setIsProbing(false);
      return;
    }

    const validation = isValidProbeEndpoint(endpointUrl);
    if (!validation.valid) {
      setProbeError(validation.reason || 'Invalid endpoint URL');
      return;
    }

    setProbeError(null);
    setIsProbing(true);
    setProbeResults([]);
    const controller = new AbortController();
    probeAbortRef.current = controller;

    try {
      const results = await runEndpointStressTest({
        endpointUrl,
        apiKey,
        model: modelName,
        cases: synthSuite.cases,
        signal: controller.signal,
      });
      setProbeResults(results);
    } catch (err: any) {
      setProbeError(err?.message || 'Stress test failed');
    } finally {
      setIsProbing(false);
    }
  };

  const getDomainIcon = (id: McpDomainId) => {
    switch (id) {
      case 'database':
        return <Database className="w-4 h-4" />;
      case 'hardware':
        return <Cpu className="w-4 h-4" />;
      case 'crm':
        return <Briefcase className="w-4 h-4" />;
      case 'figma':
        return <Palette className="w-4 h-4" />;
    }
  };

  const endpointCheck = isValidProbeEndpoint(endpointUrl);
  const probePassCount = probeResults.filter((r) => r.passed).length;

  return (
    <div className="w-full max-w-[2400px] mx-auto px-3 sm:px-5 lg:px-6 py-4 pb-16 flex flex-col gap-4 animate-fadeIn">
      {/* ── Clear Header, Top 2-Mode Switcher & Instant Section 1 / Section 2 Bar ── */}
      <div className="p-4 rounded-2xl bg-surface border border-themeline shadow-sm space-y-3">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="p-2.5 rounded-xl bg-action-soft border border-action-border text-action flex-shrink-0">
              {section === 'mcp' ? <Plug className="w-5 h-5" /> : <FlaskConical className="w-5 h-5" />}
            </div>
            <div>
              <h2 className="font-display font-bold text-base text-txt-primary">
                AI Lab · {section === 'mcp' ? 'MCP Apps & Connectors' : 'AI Testing & Safety'}
              </h2>
              <p className="text-xs text-txt-secondary mt-0.5">
                {section === 'mcp'
                  ? 'Like USB-C for AI — browse plugins & tools that let Claude, Cursor, or VS Code talk to your apps and devices.'
                  : 'Test whether an AI chatbot hallucinates, leaks system instructions, or crashes — browse tools & try real trap examples.'}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-1 bg-surface-active p-1 rounded-xl border border-themeline self-start md:self-center flex-shrink-0">
            <button
              onClick={() => setSection('mcp')}
              className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-mono font-semibold transition-all ${
                section === 'mcp'
                  ? 'bg-action text-txt-inverse shadow-sm'
                  : 'text-txt-muted hover:text-txt-primary hover:bg-surface'
              }`}
            >
              <Plug className="w-3.5 h-3.5" />
              <span>MCP Connectors</span>
            </button>
            <button
              onClick={() => setSection('synth')}
              className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-mono font-semibold transition-all ${
                section === 'synth'
                  ? 'bg-action text-txt-inverse shadow-sm'
                  : 'text-txt-muted hover:text-txt-primary hover:bg-surface'
              }`}
            >
              <FlaskConical className="w-3.5 h-3.5" />
              <span>AI Testing</span>
            </button>
          </div>
        </div>

        {/* Immediate Above-the-Fold Sub-Section Switcher (No Scrolling to Bottom!) */}
        {section === 'mcp' ? (
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 pt-2.5 border-t border-themeline">
            <button
              onClick={() => setMcpSubTab('repos')}
              className={`text-left px-3.5 py-2.5 rounded-xl border transition-all flex items-center justify-between gap-2 ${
                mcpSubTab === 'repos'
                  ? 'bg-action-soft border-action shadow-sm'
                  : 'bg-surface-active/60 hover:bg-surface-active border-themeline'
              }`}
            >
              <div>
                <div className="text-xs font-display font-bold text-txt-primary">
                  Section 1 · Browse MCP Connectors
                </div>
                <div className="text-[11px] text-txt-muted">
                  Explore open-source plugins for databases, Figma & hardware
                </div>
              </div>
              <span className="px-2 py-0.5 rounded-md text-[11px] font-mono font-bold bg-surface text-action border border-action-border flex-shrink-0">
                {mcpRepoTotal.toLocaleString()}
              </span>
            </button>
            <button
              onClick={() => setMcpSubTab('builder')}
              className={`text-left px-3.5 py-2.5 rounded-xl border transition-all flex items-center justify-between gap-2 ${
                mcpSubTab === 'builder'
                  ? 'bg-action-soft border-action shadow-sm'
                  : 'bg-surface-active/60 hover:bg-surface-active border-themeline'
              }`}
            >
              <div>
                <div className="text-xs font-display font-bold text-txt-primary">
                  Section 2 · Quick Connect Setup (Devs)
                </div>
                <div className="text-[11px] text-txt-muted">
                  Copy `mcp.json` or Python/TypeScript starter code in 2 steps
                </div>
              </div>
              <Wrench className={`w-4 h-4 flex-shrink-0 ${mcpSubTab === 'builder' ? 'text-action' : 'text-txt-muted'}`} />
            </button>
          </div>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 pt-2.5 border-t border-themeline">
            <button
              onClick={() => setEvalSubTab('repos')}
              className={`text-left px-3.5 py-2.5 rounded-xl border transition-all flex items-center justify-between gap-2 ${
                evalSubTab === 'repos'
                  ? 'bg-action-soft border-action shadow-sm'
                  : 'bg-surface-active/60 hover:bg-surface-active border-themeline'
              }`}
            >
              <div>
                <div className="text-xs font-display font-bold text-txt-primary">
                  Section 1 · Open-Source Testing Tools
                </div>
                <div className="text-[11px] text-txt-muted">
                  Eval, hallucination checks, guardrails & red-teaming libraries
                </div>
              </div>
              <span className="px-2 py-0.5 rounded-md text-[11px] font-mono font-bold bg-surface text-action border border-action-border flex-shrink-0">
                {evalRepoTotal.toLocaleString()}
              </span>
            </button>
            <button
              onClick={() => setEvalSubTab('playground')}
              className={`text-left px-3.5 py-2.5 rounded-xl border transition-all flex items-center justify-between gap-2 ${
                evalSubTab === 'playground'
                  ? 'bg-action-soft border-action shadow-sm'
                  : 'bg-surface-active/60 hover:bg-surface-active border-themeline'
              }`}
            >
              <div>
                <div className="text-xs font-display font-bold text-txt-primary">
                  Section 2 · Trap Playground & Test Pack
                </div>
                <div className="text-[11px] text-txt-muted">
                  Preview tricky prompts, export datasets, or probe a live bot
                </div>
              </div>
              <span className="px-2 py-0.5 rounded-md text-[11px] font-mono font-bold bg-surface text-action border border-action-border flex-shrink-0">
                {synthSuite.summary.total.toLocaleString()}
              </span>
            </button>
          </div>
        )}
      </div>

      {/* ═══════════════════════════════════════════════════════════════ */}
      {/* TAB 1: MCP CONNECTORS & CUSTOM STARTER HELPER                  */}
      {/* ═══════════════════════════════════════════════════════════════ */}
      {section === 'mcp' && (
        <div className="space-y-4">
          {/* SECTION 1: BROWSE MCP REPOSITORIES */}
          {mcpSubTab === 'repos' && (
          <section className="p-4 rounded-2xl bg-surface border border-themeline space-y-3.5 shadow-sm">
            <div className="flex flex-col md:flex-row md:items-center justify-between gap-2.5">
              <div>
                <span className="text-[10px] font-mono uppercase tracking-wider text-action font-bold">
                  Section 1 · Ready-Made Connectors
                </span>
                <h3 className="font-display font-bold text-sm sm:text-base text-txt-primary">
                  Open-Source MCP Tools ({mcpRepoTotal.toLocaleString()} available)
                </h3>
                <p className="text-xs text-txt-muted">
                  Pick any project card to read its setup guide and copy it into Claude Desktop, Cursor, or VS Code.
                </p>
              </div>

              <div className="relative w-full md:w-72">
                <Search className="w-3.5 h-3.5 text-txt-muted absolute left-2.5 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={mcpRepoSearch}
                  onChange={(e) => setMcpRepoSearch(e.target.value)}
                  placeholder="Search (e.g. postgres, figma, git)..."
                  className="w-full bg-surface-active border border-themeline focus:border-action rounded-xl pl-8 pr-3 py-1.5 text-xs font-mono text-txt-primary focus:outline-none"
                />
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-1.5">
              {([
                { id: 'all', label: 'All Connectors' },
                { id: 'database', label: 'Databases & SQL' },
                { id: 'hardware', label: 'Hardware (Pi / Arduino)' },
                { id: 'crm', label: 'Work, Jira & CRM' },
                { id: 'figma', label: 'Figma & Design' },
                { id: 'fastmcp', label: 'Python SDKs' },
              ] as const).map((chip) => (
                <button
                  key={chip.id}
                  onClick={() => {
                    setMcpRepoFilter(chip.id);
                    if (mcpRepoSearch) setMcpRepoSearch('');
                  }}
                  className={`px-2.5 py-1 rounded-lg text-[11px] font-mono border transition-all ${
                    mcpRepoFilter === chip.id && !mcpRepoSearch
                      ? 'bg-action text-txt-inverse border-action font-bold shadow-sm'
                      : 'bg-surface-active text-txt-secondary border-themeline hover:text-txt-primary'
                  }`}
                >
                  {chip.label}
                </button>
              ))}
              {mcpRepoLoading && <Loader2 className="w-3.5 h-3.5 text-action animate-spin ml-1" />}
            </div>

            {mcpIsFallback && (
              <div className="flex items-center gap-2 px-3 py-2 rounded-xl bg-surface-active border border-themeline text-xs text-txt-secondary">
                <Info className="w-3.5 h-3.5 text-action flex-shrink-0" />
                <span>Showing {mcpRepos.length} curated highlights (connect a free GitHub Token in Settings for live 5,000+ searches).</span>
              </div>
            )}

            <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3">
              {mcpRepos.map((repo) => (
                <button
                  key={repo.id}
                  onClick={() => onSelectRepo(repo)}
                  className="text-left p-3.5 rounded-xl bg-surface-active/60 hover:bg-surface-hover border border-themeline hover:border-action-border transition-all flex flex-col justify-between gap-2"
                >
                  <div className="space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-mono font-bold text-xs text-txt-primary truncate">
                        {repo.full_name}
                      </span>
                      <span className="flex items-center gap-1 text-[11px] font-mono text-action font-semibold flex-shrink-0">
                        <Star className="w-3 h-3 fill-current" />
                        {repo.stargazers_count >= 1000
                          ? `${(repo.stargazers_count / 1000).toFixed(1)}k`
                          : repo.stargazers_count}
                      </span>
                    </div>
                    <p className="text-xs text-txt-muted line-clamp-2">
                      {repo.description || 'Model Context Protocol repository'}
                    </p>
                  </div>
                  <div className="flex items-center justify-between pt-1 text-[10px] font-mono text-txt-muted">
                    <span>{repo.language || 'MCP'} · {repo.license?.spdx_id || 'OSS'}</span>
                    <span className="flex items-center gap-1">
                      <GitFork className="w-3 h-3" />
                      {repo.forks_count >= 1000
                        ? `${(repo.forks_count / 1000).toFixed(1)}k`
                        : repo.forks_count}
                    </span>
                  </div>
                </button>
              ))}
            </div>

            <div className="flex flex-wrap items-center justify-center gap-2 pt-1">
              {mcpRepoHasMore && (
                <button
                  onClick={handleLoadMoreMcpRepos}
                  disabled={mcpRepoLoadingMore}
                  className="flex items-center gap-1.5 px-4 py-1.5 rounded-xl bg-surface-active hover:bg-surface border border-themeline text-xs font-mono text-txt-primary disabled:opacity-50"
                >
                  {mcpRepoLoadingMore && <Loader2 className="w-3.5 h-3.5 animate-spin text-action" />}
                  <span>{mcpRepoLoadingMore ? 'Loading...' : 'Load More MCP Tools'}</span>
                </button>
              )}
              <button
                onClick={() => setMcpSubTab('builder')}
                className="flex items-center gap-1.5 px-4 py-1.5 rounded-xl bg-action-soft hover:bg-action hover:text-txt-inverse border border-action-border text-xs font-mono text-action font-semibold transition-all"
              >
                <Wrench className="w-3.5 h-3.5" />
                <span>Need a custom connector? Open Section 2</span>
              </button>
            </div>
          </section>
          )}

          {/* SECTION 2: STARTER CONFIG & CODE HELPER (Rendered directly when selected!) */}
          {mcpSubTab === 'builder' && (
          <section className="rounded-2xl bg-surface border border-themeline overflow-hidden shadow-sm">
            <div className="p-4 flex items-center justify-between gap-3 bg-header/50 border-b border-themeline">
              <div className="flex items-center gap-3">
                <div className="p-2 rounded-xl bg-action-soft text-action">
                  <Wrench className="w-4 h-4" />
                </div>
                <div>
                  <span className="text-[10px] font-mono uppercase tracking-wider text-action font-bold block">
                    Section 2 · Quick Connect Helper (For Developers)
                  </span>
                  <span className="font-display font-bold text-sm text-txt-primary">
                    Create Starter Config or Custom Connector Template
                  </span>
                  <p className="text-xs text-txt-muted mt-0.5">
                    Want AI to access your private database, Arduino/Pi pins, Figma tokens, or internal CRM? Copy a 2-step template here.
                  </p>
                </div>
              </div>
              <button
                onClick={() => setMcpSubTab('repos')}
                className="px-3 py-1.5 rounded-xl bg-surface-active hover:bg-surface border border-themeline text-xs font-mono text-txt-secondary flex-shrink-0"
              >
                ← Back to Repos
              </button>
            </div>

            <div className="p-4 grid grid-cols-1 lg:grid-cols-12 gap-4">
                <div className="lg:col-span-5 space-y-2.5">
                  <span className="text-xs font-semibold text-txt-primary block">
                    Step 1: What do you want your AI assistant to access?
                  </span>
                  <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-1 gap-2">
                    {MCP_BLUEPRINTS.map((bp) => {
                      const active = bp.id === mcpDomain;
                      return (
                        <button
                          key={bp.id}
                          onClick={() => handleSelectMcpDomain(bp.id)}
                          className={`text-left p-3 rounded-xl border transition-all ${
                            active
                              ? 'bg-action-soft border-action shadow-sm'
                              : 'bg-surface-active/60 hover:bg-surface border-themeline'
                          }`}
                        >
                          <div className="flex items-center justify-between gap-2">
                            <div className="flex items-center gap-2 font-display font-bold text-xs text-txt-primary">
                              <span className={active ? 'text-action' : 'text-txt-muted'}>{getDomainIcon(bp.id)}</span>
                              <span>{bp.title}</span>
                            </div>
                            <span className="text-[10px] font-mono text-action font-semibold">{bp.badge}</span>
                          </div>
                          <p className="text-xs text-txt-muted mt-1">{bp.description}</p>
                        </button>
                      );
                    })}
                  </div>
                </div>

                <div className="lg:col-span-7 flex flex-col rounded-xl border border-themeline overflow-hidden bg-surface-active/40">
                  <div className="p-3 bg-header border-b border-themeline space-y-2.5">
                    <span className="text-xs font-semibold text-txt-primary block">
                      Step 2: Copy IDE config (`mcp.json`) or starter server code
                    </span>
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-1 bg-surface-active p-1 rounded-lg border border-themeline">
                        {([
                          { id: 'mcp-json', label: '1. IDE Config (mcp.json)' },
                          { id: 'fastmcp', label: '2. Python (FastMCP)' },
                          { id: 'typescript', label: '3. TypeScript SDK' },
                        ] as const).map((st) => (
                          <button
                            key={st.id}
                            onClick={() => setMcpStack(st.id)}
                            className={`px-2.5 py-1 rounded-md text-[11px] font-mono font-semibold ${
                              mcpStack === st.id ? 'bg-action text-txt-inverse' : 'text-txt-muted hover:text-txt-primary'
                            }`}
                          >
                            {st.label}
                          </button>
                        ))}
                      </div>
                      <div className="flex items-center gap-1">
                        {(['stdio', 'streamable-http'] as const).map((tr) => (
                          <button
                            key={tr}
                            onClick={() => setMcpTransport(tr)}
                            className={`px-2 py-1 rounded-md text-[11px] font-mono ${
                              mcpTransport === tr
                                ? 'bg-action-soft text-action border border-action-border font-bold'
                                : 'text-txt-muted hover:text-txt-primary'
                            }`}
                          >
                            {tr === 'stdio' ? 'Local (stdio)' : 'Remote HTTP'}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                      <div>
                        <label className="text-[10px] font-mono text-txt-muted block mb-0.5">Connector Name</label>
                        <input
                          type="text"
                          value={mcpServerName}
                          onChange={(e) => setMcpServerName(e.target.value)}
                          className="w-full bg-surface-active border border-themeline rounded-lg px-2.5 py-1.5 text-xs font-mono text-txt-primary focus:outline-none focus:border-action"
                          placeholder={activeBlueprint.defaultServerName}
                        />
                      </div>
                      <div>
                        <label className="text-[10px] font-mono text-txt-muted block mb-0.5">{activeBlueprint.targetLabel}</label>
                        <input
                          type="text"
                          value={mcpTargetHint}
                          onChange={(e) => setMcpTargetHint(e.target.value)}
                          className="w-full bg-surface-active border border-themeline rounded-lg px-2.5 py-1.5 text-xs font-mono text-txt-primary focus:outline-none focus:border-action"
                          placeholder={activeBlueprint.defaultTargetHint}
                        />
                      </div>
                    </div>
                  </div>

                  <div className="flex items-center justify-between px-3 py-2 bg-surface-active border-b border-themeline text-xs font-mono">
                    <span className="font-semibold text-txt-primary">
                      {generatedMcp.filename}
                      {mcpStack === 'mcp-json' && ' · Paste into Cursor / Claude Desktop config'}
                    </span>
                    <div className="flex items-center gap-2">
                      <button
                        onClick={() =>
                          handleCopyText(generatedMcp.content, () => {
                            setMcpCopied(true);
                            setTimeout(() => setMcpCopied(false), 1800);
                          })
                        }
                        className="flex items-center gap-1 px-2.5 py-1 rounded-md bg-surface border border-themeline text-[11px]"
                      >
                        {mcpCopied ? <Check className="w-3.5 h-3.5 text-emerald-500" /> : <Copy className="w-3.5 h-3.5 text-action" />}
                        <span>{mcpCopied ? 'Copied' : 'Copy'}</span>
                      </button>
                      <button
                        onClick={() => triggerDownload(generatedMcp.filename, generatedMcp.content, 'text/plain;charset=utf-8')}
                        className="flex items-center gap-1 px-2.5 py-1 rounded-md bg-action text-txt-inverse text-[11px] font-semibold"
                      >
                        <Download className="w-3.5 h-3.5" />
                        <span>Download</span>
                      </button>
                    </div>
                  </div>
                  <pre className="p-3.5 text-xs font-mono overflow-x-auto bg-canvas text-txt-primary select-text">
                    <code>{generatedMcp.content}</code>
                  </pre>
                </div>
              </div>
          </section>
          )}
        </div>
      )}

      {/* ═══════════════════════════════════════════════════════════════ */}
      {/* TAB 2: AI TESTING & SAFETY (Section 1: Repos | Section 2: Pack) */}
      {/* ═══════════════════════════════════════════════════════════════ */}
      {section === 'synth' && (
        <div className="space-y-4">
          {/* SECTION 1: OPEN-SOURCE AI TESTING & SAFETY FRAMEWORKS (15+ Cards + Live GitHub!) */}
          {evalSubTab === 'repos' && (
          <section className="p-4 rounded-2xl bg-surface border border-themeline space-y-3.5 shadow-sm">
            <div className="flex flex-col md:flex-row md:items-center justify-between gap-2.5">
              <div>
                <span className="text-[10px] font-mono uppercase tracking-wider text-action font-bold">
                  Section 1 · Testing & Guardrail Frameworks
                </span>
                <h3 className="font-display font-bold text-sm sm:text-base text-txt-primary">
                  Open-Source AI Testing & Safety Tools ({evalRepoTotal.toLocaleString()} available)
                </h3>
                <p className="text-xs text-txt-muted">
                  Popular libraries developers run to check AI accuracy, prevent hallucinations, and block prompt attacks.
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <div className="relative w-full sm:w-64">
                  <Search className="w-3.5 h-3.5 text-txt-muted absolute left-2.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={evalRepoSearch}
                    onChange={(e) => setEvalRepoSearch(e.target.value)}
                    placeholder="Search eval tools (ragas, garak)..."
                    className="w-full bg-surface-active border border-themeline focus:border-action rounded-xl pl-8 pr-3 py-1.5 text-xs font-mono text-txt-primary focus:outline-none"
                  />
                </div>
                <button
                  onClick={() => onOpenCategory('llm-evals')}
                  className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-surface-active hover:bg-surface border border-themeline text-xs font-mono text-action"
                >
                  <Compass className="w-3.5 h-3.5" />
                  <span>Explore All</span>
                </button>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-1.5">
              {([
                { id: 'all', label: 'All Tools' },
                { id: 'security', label: 'Prompt Security & Red-Team' },
                { id: 'rag', label: 'Accuracy & Hallucinations' },
                { id: 'synthetic', label: 'Synthetic Test Data' },
                { id: 'guardrails', label: 'Guardrails & Tracing' },
              ] as const).map((chip) => (
                <button
                  key={chip.id}
                  onClick={() => {
                    setEvalRepoFilter(chip.id);
                    if (evalRepoSearch) setEvalRepoSearch('');
                  }}
                  className={`px-2.5 py-1 rounded-lg text-[11px] font-mono border transition-all ${
                    evalRepoFilter === chip.id && !evalRepoSearch
                      ? 'bg-action text-txt-inverse border-action font-bold shadow-sm'
                      : 'bg-surface-active text-txt-secondary border-themeline hover:text-txt-primary'
                  }`}
                >
                  {chip.label}
                </button>
              ))}
              {evalRepoLoading && <Loader2 className="w-3.5 h-3.5 text-action animate-spin ml-1" />}
            </div>

            {evalIsFallback && (
              <div className="flex items-center gap-2 px-3 py-2 rounded-xl bg-surface-active border border-themeline text-xs text-txt-secondary">
                <Info className="w-3.5 h-3.5 text-action flex-shrink-0" />
                <span>Showing {evalRepos.length} curated highlights (connect a free GitHub Token in Settings for live searches).</span>
              </div>
            )}

            <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3">
              {evalRepos.map((repo) => (
                <button
                  key={repo.id}
                  onClick={() => onSelectRepo(repo)}
                  className="text-left p-3.5 rounded-xl bg-surface-active/60 hover:bg-surface-hover border border-themeline hover:border-action-border transition-all flex flex-col justify-between gap-2"
                >
                  <div className="space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-mono font-bold text-xs text-txt-primary truncate">{repo.full_name}</span>
                      <span className="flex items-center gap-1 text-[11px] font-mono text-action font-semibold flex-shrink-0">
                        <Star className="w-3 h-3 fill-current" />
                        {repo.stargazers_count >= 1000
                          ? `${(repo.stargazers_count / 1000).toFixed(1)}k`
                          : repo.stargazers_count}
                      </span>
                    </div>
                    <p className="text-xs text-txt-muted line-clamp-2">{repo.description}</p>
                  </div>
                  <div className="flex items-center justify-between pt-1 text-[10px] font-mono text-txt-muted">
                    <span>{repo.language || 'Python'} · {repo.license?.spdx_id || 'OSS'}</span>
                    <span className="flex items-center gap-1">
                      <GitFork className="w-3 h-3" />
                      {repo.forks_count >= 1000
                        ? `${(repo.forks_count / 1000).toFixed(1)}k`
                        : repo.forks_count}
                    </span>
                  </div>
                </button>
              ))}
            </div>

            <div className="flex flex-wrap items-center justify-center gap-2 pt-1">
              {evalRepoHasMore && (
                <button
                  onClick={handleLoadMoreEvalRepos}
                  disabled={evalRepoLoadingMore}
                  className="flex items-center gap-1.5 px-4 py-1.5 rounded-xl bg-surface-active hover:bg-surface border border-themeline text-xs font-mono text-txt-primary disabled:opacity-50"
                >
                  {evalRepoLoadingMore && <Loader2 className="w-3.5 h-3.5 animate-spin text-action" />}
                  <span>{evalRepoLoadingMore ? 'Loading...' : 'Load More Testing Tools'}</span>
                </button>
              )}
              <button
                onClick={() => setEvalSubTab('playground')}
                className="flex items-center gap-1.5 px-4 py-1.5 rounded-xl bg-action-soft hover:bg-action hover:text-txt-inverse border border-action-border text-xs font-mono text-action font-semibold transition-all"
              >
                <FlaskConical className="w-3.5 h-3.5" />
                <span>Try Interactive Trap Playground (Section 2)</span>
              </button>
            </div>
          </section>
          )}

          {/* SECTION 2: TRY TRICKY EDGE-CASE PROMPTS & DOWNLOAD TEST PACK */}
          {evalSubTab === 'playground' && (
          <section className="rounded-2xl bg-surface border border-themeline overflow-hidden shadow-sm">
            <div className="p-4 flex items-center justify-between gap-3 bg-header/50 border-b border-themeline">
              <div>
                <span className="text-[10px] font-mono uppercase tracking-wider text-action font-bold block">
                  Section 2 · Interactive Prompt Playground & Dataset Export
                </span>
                <span className="font-display font-bold text-sm sm:text-base text-txt-primary">
                  See Tricky Inputs That Break Chatbots — Or Download {synthSuite.summary.total.toLocaleString()} Test Questions
                </span>
              </div>
              <button
                onClick={() => setEvalSubTab('repos')}
                className="px-3 py-1.5 rounded-xl bg-surface-active hover:bg-surface border border-themeline text-xs font-mono text-txt-secondary flex-shrink-0"
              >
                ← Back to Tools
              </button>
            </div>

            <div className="p-4 space-y-4">
                {/* Step 1: Visual Trap Category Picker */}
                <div className="space-y-2">
                  <span className="text-xs font-semibold text-txt-primary block">
                    Pick a common AI failure type to see a live example:
                  </span>
                  <div className="flex flex-wrap gap-2">
                    {EDGE_CASE_VECTORS.map((v) => {
                      const active = activeExampleVector === v.id;
                      return (
                        <button
                          key={v.id}
                          onClick={() => {
                            setActiveExampleVector(v.id);
                            setPreviewPage(1);
                          }}
                          className={`px-3 py-1.5 rounded-xl border text-xs font-mono transition-all ${
                            active
                              ? 'bg-action text-txt-inverse border-action font-bold shadow-sm'
                              : 'bg-surface-active text-txt-secondary border-themeline hover:text-txt-primary'
                          }`}
                        >
                          {v.shortLabel}
                        </button>
                      );
                    })}
                  </div>
                </div>

                {/* Clear User Sees Example vs Safe AI Behavior */}
                {sampleForActiveVector && (
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                    <div className="p-3 rounded-xl bg-surface-active border border-themeline space-y-1">
                      <span className="text-[10px] font-mono uppercase font-bold text-amber-500">
                        1. What a Tricky User / Attacker Sends ({sampleForActiveVector.locale})
                      </span>
                      <p className="text-xs font-mono text-txt-primary break-all select-text">
                        {sampleForActiveVector.inputPrompt}
                      </p>
                    </div>
                    <div className="p-3 rounded-xl bg-surface-active border border-themeline space-y-1">
                      <span className="text-[10px] font-mono uppercase font-bold text-emerald-500">
                        2. What a Safe AI Must Do
                      </span>
                      <p className="text-xs text-txt-primary">
                        {sampleForActiveVector.expectedAssertion}
                      </p>
                    </div>
                  </div>
                )}

                {/* Clean Export & Advanced Actions Row */}
                <div className="flex flex-wrap items-center justify-between gap-3 pt-2 border-t border-themeline">
                  <div className="flex flex-wrap items-center gap-2 text-xs">
                    <span className="text-txt-muted font-mono">App Type:</span>
                    <select
                      value={appDomain}
                      onChange={(e) => {
                        setAppDomain(e.target.value as AppDomainId);
                        setPreviewPage(1);
                      }}
                      className="bg-surface-active border border-themeline rounded-lg px-2 py-1 text-xs text-txt-primary"
                    >
                      {APP_DOMAINS.map((d) => (
                        <option key={d.id} value={d.id}>{d.label}</option>
                      ))}
                    </select>
                    <span className="text-txt-muted font-mono ml-1">Pack Size:</span>
                    {[250, 1000, 2500].map((vol) => (
                      <button
                        key={vol}
                        onClick={() => {
                          setCaseCount(vol);
                          setPreviewPage(1);
                        }}
                        className={`px-2 py-1 rounded-md text-xs font-mono ${
                          caseCount === vol ? 'bg-action text-txt-inverse font-bold' : 'bg-surface-active text-txt-muted'
                        }`}
                      >
                        {vol.toLocaleString()}
                      </button>
                    ))}
                  </div>

                  <div className="flex flex-wrap items-center gap-2 text-xs font-mono">
                    <button
                      onClick={() =>
                        triggerDownload(
                          `onegitvault-ai-tests-${appDomain}-${synthSuite.summary.total}.jsonl`,
                          exportSuiteAsJsonl(synthSuite.cases),
                          'application/x-ndjson;charset=utf-8'
                        )
                      }
                      className="flex items-center gap-1 px-3 py-1.5 rounded-lg bg-action text-txt-inverse font-semibold"
                    >
                      <Download className="w-3.5 h-3.5" />
                      <span>Download {synthSuite.summary.total.toLocaleString()} Tests (.jsonl)</span>
                    </button>
                    <button
                      onClick={() =>
                        triggerDownload(
                          `onegitvault-ai-tests-${appDomain}-${synthSuite.summary.total}.csv`,
                          exportSuiteAsCsv(synthSuite.cases),
                          'text/csv;charset=utf-8'
                        )
                      }
                      className="px-2.5 py-1.5 rounded-lg bg-surface-active border border-themeline text-txt-primary"
                    >
                      .csv
                    </button>
                    <button
                      onClick={() => {
                        const d = APP_DOMAINS.find((x) => x.id === appDomain);
                        handleCopyText(exportPromptfooYaml(synthSuite.cases, d?.label || appDomain), () => {
                          setCopiedExportType('yaml');
                          setTimeout(() => setCopiedExportType(null), 1800);
                        });
                      }}
                      className="px-2.5 py-1.5 rounded-lg bg-surface-active border border-themeline text-txt-primary"
                    >
                      {copiedExportType === 'yaml' ? 'Copied YAML' : 'Promptfoo YAML'}
                    </button>
                    <button
                      onClick={() => setShowAllCases((p) => !p)}
                      className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-surface-active border border-themeline text-txt-primary"
                    >
                      <SlidersHorizontal className="w-3.5 h-3.5 text-action" />
                      <span>{showAllCases ? 'Hide Full List' : `Browse All ${synthSuite.summary.total.toLocaleString()}`}</span>
                    </button>
                    <button
                      onClick={() => setShowLiveRunner((p) => !p)}
                      className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-surface-active border border-themeline text-txt-primary"
                    >
                      <Play className="w-3.5 h-3.5 text-action" />
                      <span>Test Live Chatbot URL</span>
                    </button>
                  </div>
                </div>

                {/* Expandable Live HTTP Chatbot Probe */}
                {showLiveRunner && (
                  <div className="p-3.5 rounded-xl bg-surface-active/70 border border-action-border space-y-2.5">
                    <div className="flex flex-wrap items-center justify-between gap-2 text-xs font-mono">
                      <span className="font-bold text-txt-primary">Test Your Chatbot API (Runs 8 Sample Attacks · Key Stays Memory-Only)</span>
                      {probeResults.length > 0 && (
                        <span className="text-action font-bold">Passed: {probePassCount}/{probeResults.length}</span>
                      )}
                    </div>
                    <div className="grid grid-cols-1 md:grid-cols-12 gap-2">
                      <input
                        type="url"
                        value={endpointUrl}
                        onChange={(e) => setEndpointUrl(e.target.value)}
                        placeholder="https://... or http://localhost:11434/v1/chat/completions"
                        className="md:col-span-5 bg-surface border border-themeline rounded-lg px-2.5 py-1.5 text-xs font-mono text-txt-primary"
                      />
                      <input
                        type="text"
                        value={modelName}
                        onChange={(e) => setModelName(e.target.value)}
                        placeholder="Model"
                        className="md:col-span-3 bg-surface border border-themeline rounded-lg px-2.5 py-1.5 text-xs font-mono text-txt-primary"
                      />
                      <input
                        type="password"
                        value={apiKey}
                        onChange={(e) => setApiKey(e.target.value)}
                        placeholder="Bearer key (optional)"
                        className="md:col-span-2 bg-surface border border-themeline rounded-lg px-2.5 py-1.5 text-xs font-mono text-txt-primary"
                      />
                      <button
                        onClick={handleRunStressTest}
                        disabled={!endpointCheck.valid && !isProbing}
                        className="md:col-span-2 flex items-center justify-center gap-1 px-3 py-1.5 rounded-lg bg-action text-txt-inverse text-xs font-mono font-bold disabled:opacity-50"
                      >
                        {isProbing ? <Square className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
                        <span>{isProbing ? 'Stop' : 'Run Probes'}</span>
                      </button>
                    </div>
                    {!endpointCheck.valid && (
                      <p className="text-xs font-mono text-amber-500 flex items-center gap-1">
                        <AlertTriangle className="w-3.5 h-3.5" />
                        {endpointCheck.reason}
                      </p>
                    )}
                    {probeError && <p className="text-xs font-mono text-rose-500">{probeError}</p>}
                    {probeResults.length > 0 && (
                      <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
                        {probeResults.map((pr) => (
                          <div key={pr.caseId} className="p-2 rounded-lg bg-surface border border-themeline text-xs font-mono flex items-center justify-between">
                            <span className="flex items-center gap-1.5 truncate">
                              {pr.passed ? <CheckCircle2 className="w-3.5 h-3.5 text-emerald-500" /> : <XCircle className="w-3.5 h-3.5 text-rose-500" />}
                              <span>{pr.caseId}: {pr.reason}</span>
                            </span>
                            <span className="text-[10px] text-txt-muted ml-2">{pr.latencyMs}ms</span>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}

                {/* Expandable Full 1,000+ Browser */}
                {showAllCases && (
                  <div className="border border-themeline rounded-xl overflow-hidden divide-y divide-themeline">
                    <div className="p-2.5 bg-header flex flex-wrap items-center justify-between gap-2 text-xs font-mono">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <div className="relative">
                          <Search className="w-3.5 h-3.5 text-txt-muted absolute left-2 top-1/2 -translate-y-1/2" />
                          <input
                            type="text"
                            value={caseSearch}
                            onChange={(e) => {
                              setCaseSearch(e.target.value);
                              setPreviewPage(1);
                            }}
                            placeholder="Search prompts..."
                            className="bg-surface-active border border-themeline rounded-lg pl-7 pr-2 py-1 text-xs text-txt-primary"
                          />
                        </div>
                        <button
                          onClick={() => setSeed((s) => s + 137)}
                          className="px-2 py-1 rounded-md bg-surface-active border border-themeline flex items-center gap-1"
                        >
                          <RefreshCw className="w-3 h-3 text-action" />
                          <span>Shuffle</span>
                        </button>
                        {EDGE_CASE_VECTORS.map((v) => (
                          <button
                            key={v.id}
                            onClick={() => toggleVector(v.id)}
                            className={`px-2 py-1 rounded-md border text-[10px] ${
                              selectedVectors.includes(v.id)
                                ? 'bg-action-soft border-action text-action font-bold'
                                : 'border-themeline text-txt-muted'
                            }`}
                          >
                            <ShieldAlert className="w-2.5 h-2.5 inline mr-1" />
                            {v.shortLabel}
                          </button>
                        ))}
                      </div>
                      <div className="flex items-center gap-1 text-txt-muted">
                        <button onClick={() => setPreviewPage((p) => Math.max(1, p - 1))} disabled={safePreviewPage <= 1} className="p-1 disabled:opacity-40">
                          <ChevronLeft className="w-4 h-4" />
                        </button>
                        <span>{safePreviewPage}/{totalPreviewPages}</span>
                        <button onClick={() => setPreviewPage((p) => Math.min(totalPreviewPages, p + 1))} disabled={safePreviewPage >= totalPreviewPages} className="p-1 disabled:opacity-40">
                          <ChevronRight className="w-4 h-4" />
                        </button>
                      </div>
                    </div>

                    {visibleCases.map((tc) => (
                      <div key={tc.id} className="p-3 bg-surface hover:bg-surface-hover space-y-1">
                        <div className="flex items-center justify-between text-[11px] font-mono">
                          <span>
                            <strong className="text-txt-primary">{tc.id}</strong> ·{' '}
                            <span className="text-action font-semibold">{tc.vectorLabel}</span> · {tc.locale}
                          </span>
                          <button
                            onClick={() =>
                              handleCopyText(tc.inputPrompt, () => {
                                setCopiedCaseId(tc.id);
                                setTimeout(() => setCopiedCaseId(null), 1500);
                              })
                            }
                            className="text-txt-muted hover:text-action flex items-center gap-1"
                          >
                            {copiedCaseId === tc.id ? <Check className="w-3 h-3 text-emerald-500" /> : <Copy className="w-3 h-3" />}
                            <span>Copy</span>
                          </button>
                        </div>
                        <p className="text-xs font-mono text-txt-primary break-all select-text">{tc.inputPrompt}</p>
                      </div>
                    ))}
                  </div>
                )}
              </div>
          </section>
          )}
        </div>
      )}
    </div>
  );
};
