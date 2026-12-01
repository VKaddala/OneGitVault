import React, { useState, useMemo, useRef, useEffect } from 'react';
import {
  Box,
  Typography,
  Chip,
  Button,
  Card,
  CardContent,
  TextField,
  Select,
  MenuItem,
  FormControl,
  InputLabel,
  IconButton,
  LinearProgress,
  CircularProgress,
  Collapse,
  useTheme,
  alpha
} from '@mui/material';
import HubIcon from '@mui/icons-material/Hub';
import BiotechIcon from '@mui/icons-material/Biotech';
import ContentCopyIcon from '@mui/icons-material/ContentCopy';
import CheckIcon from '@mui/icons-material/Check';
import DownloadIcon from '@mui/icons-material/Download';
import RefreshIcon from '@mui/icons-material/Refresh';
import PlayArrowIcon from '@mui/icons-material/PlayArrow';
import StopIcon from '@mui/icons-material/Stop';
import ExploreIcon from '@mui/icons-material/Explore';
import StorageIcon from '@mui/icons-material/Storage';
import MemoryIcon from '@mui/icons-material/Memory';
import WorkOutlineIcon from '@mui/icons-material/WorkOutline';
import PaletteIcon from '@mui/icons-material/Palette';
import ShieldIcon from '@mui/icons-material/Shield';
import ChevronLeftIcon from '@mui/icons-material/ChevronLeft';
import ChevronRightIcon from '@mui/icons-material/ChevronRight';
import SearchIcon from '@mui/icons-material/Search';
import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutline';
import ErrorOutlineIcon from '@mui/icons-material/ErrorOutline';
import StarIcon from '@mui/icons-material/Star';
import BuildIcon from '@mui/icons-material/Build';
import TuneIcon from '@mui/icons-material/Tune';
import InfoOutlinedIcon from '@mui/icons-material/InfoOutlined';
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
import {
  CURATED_MCP_REPOS,
  CURATED_EVAL_REPOS,
  fetchAiLabMcpRepositories,
  fetchAiLabEvalRepositories,
} from '../services/githubApi';
import { Repository } from '../types';
import { triggerHaptic } from '../utils/haptics';
import { UI_RADIUS, UI_SPACING, UI_FONT, getUniformCardSx } from '../theme/uiTokens';

interface AiLabViewProps {
  onOpenExploreCategory: (categoryId: string) => void;
  onOpenRepo: (repo: Repository) => void;
  onOpenRepoByFullName: (fullName: string) => void;
  onShowMessage: (msg: string) => void;
}

type LabMode = 'mcp' | 'synth';
type McpSubTab = 'repos' | 'builder';
type EvalSubTab = 'repos' | 'playground';
type McpRepoFilter = 'all' | 'database' | 'hardware' | 'crm' | 'figma' | 'fastmcp';
type EvalRepoFilter = 'all' | 'security' | 'rag' | 'synthetic' | 'guardrails';

const PAGE_SIZE = 10;

export const AiLabView: React.FC<AiLabViewProps> = React.memo(({
  onOpenExploreCategory,
  onOpenRepo,
  onShowMessage,
}) => {
  const theme = useTheme();
  const [mode, setMode] = useState<LabMode>('mcp');
  const [mcpSubTab, setMcpSubTab] = useState<McpSubTab>('repos');
  const [evalSubTab, setEvalSubTab] = useState<EvalSubTab>('repos');

  // ── Mode 1: MCP Repositories + Quick Connect Helper ──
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
  const [copiedMcp, setCopiedMcp] = useState<boolean>(false);

  // ── Mode 2: AI Testing Repositories + Interactive Edge-Case Examples ──
  const [evalRepoFilter, setEvalRepoFilter] = useState<EvalRepoFilter>('all');
  const [evalRepoSearch, setEvalRepoSearch] = useState<string>('');
  const [debouncedEvalSearch, setDebouncedEvalSearch] = useState<string>('');
  const [evalRepos, setEvalRepos] = useState<Repository[]>(CURATED_EVAL_REPOS);
  const [evalRepoTotal, setEvalRepoTotal] = useState<number>(CURATED_EVAL_REPOS.length);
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
  const [inspectorExpanded, setInspectorExpanded] = useState<boolean>(false);
  const [runnerExpanded, setRunnerExpanded] = useState<boolean>(false);
  const [caseSearch, setCaseSearch] = useState<string>('');
  const [previewPage, setPreviewPage] = useState<number>(1);
  const [copiedCaseId, setCopiedCaseId] = useState<string | null>(null);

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
    if (mode !== 'mcp') return;
    let cancelled = false;
    setMcpRepoLoading(true);
    setMcpRepoPage(1);

    fetchAiLabMcpRepositories(mcpRepoFilter, debouncedMcpSearch, 'stars', 1, 20)
      .then((res) => {
        if (cancelled) return;
        setMcpRepos(res.repositories);
        setMcpRepoTotal(res.totalCount);
        setMcpRepoHasMore(res.hasMore);
        setMcpIsFallback(Boolean(res.fromCache));
      })
      .finally(() => {
        if (!cancelled) setMcpRepoLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [mode, mcpRepoFilter, debouncedMcpSearch]);

  useEffect(() => {
    if (mode !== 'synth') return;
    let cancelled = false;
    setEvalRepoLoading(true);
    setEvalRepoPage(1);

    fetchAiLabEvalRepositories(evalRepoFilter, debouncedEvalSearch, 'stars', 1, 20)
      .then((res) => {
        if (cancelled) return;
        setEvalRepos(res.repositories);
        setEvalRepoTotal(res.totalCount);
        setEvalRepoHasMore(res.hasMore);
        setEvalIsFallback(Boolean(res.fromCache));
      })
      .finally(() => {
        if (!cancelled) setEvalRepoLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [mode, evalRepoFilter, debouncedEvalSearch]);

  const handleLoadMoreMcp = async () => {
    if (mcpRepoLoadingMore || !mcpRepoHasMore) return;
    setMcpRepoLoadingMore(true);
    try {
      const nextPage = mcpRepoPage + 1;
      const res = await fetchAiLabMcpRepositories(mcpRepoFilter, debouncedMcpSearch, 'stars', nextPage, 20);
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

  const handleLoadMoreEval = async () => {
    if (evalRepoLoadingMore || !evalRepoHasMore) return;
    setEvalRepoLoadingMore(true);
    try {
      const nextPage = evalRepoPage + 1;
      const res = await fetchAiLabEvalRepositories(evalRepoFilter, debouncedEvalSearch, 'stars', nextPage, 20);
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

  const handleSelectBlueprint = (id: McpDomainId) => {
    triggerHaptic(8);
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
      if (q) {
        return (
          tc.inputPrompt.toLowerCase().includes(q) ||
          tc.id.toLowerCase().includes(q) ||
          tc.locale.toLowerCase().includes(q)
        );
      }
      return true;
    });
  }, [synthSuite.cases, caseSearch]);

  const totalPages = Math.max(1, Math.ceil(filteredCases.length / PAGE_SIZE));
  const safePage = Math.min(previewPage, totalPages);
  const visibleCases = useMemo(() => {
    const start = (safePage - 1) * PAGE_SIZE;
    return filteredCases.slice(start, start + PAGE_SIZE);
  }, [filteredCases, safePage]);

  const triggerDownload = (filename: string, content: string, mimeType: string) => {
    triggerHaptic(12);
    const blob = new Blob([content], { type: mimeType });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    onShowMessage(`Exported ${filename}`);
  };

  const handleCopy = (text: string, msg: string, onDone?: () => void) => {
    triggerHaptic(10);
    navigator.clipboard
      .writeText(text)
      .then(() => {
        onShowMessage(msg);
        onDone?.();
      })
      .catch(() => {});
  };

  const toggleVector = (id: EdgeCaseVectorId) => {
    triggerHaptic(8);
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

    triggerHaptic(12);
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

  const getBlueprintIcon = (id: McpDomainId) => {
    switch (id) {
      case 'database':
        return <StorageIcon sx={{ fontSize: 16 }} />;
      case 'hardware':
        return <MemoryIcon sx={{ fontSize: 16 }} />;
      case 'crm':
        return <WorkOutlineIcon sx={{ fontSize: 16 }} />;
      case 'figma':
        return <PaletteIcon sx={{ fontSize: 16 }} />;
    }
  };

  const cardSurface = getUniformCardSx(theme);

  const endpointCheck = isValidProbeEndpoint(endpointUrl);
  const probePassCount = probeResults.filter((r) => r.passed).length;

  return (
    <Box sx={{ px: UI_SPACING.pageX, pt: 1.25, pb: 12, maxWidth: 960, mx: 'auto' }}>
      {/* ── Friendly Top Explainer Header ── */}
      <Card sx={{ ...cardSurface, mb: UI_SPACING.sectionGap }}>
        <CardContent sx={{ p: UI_SPACING.cardPad, display: 'flex', flexDirection: 'column', gap: 1.35 }}>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
            {mode === 'mcp' ? (
              <HubIcon color="primary" sx={{ fontSize: 26 }} />
            ) : (
              <BiotechIcon color="primary" sx={{ fontSize: 26 }} />
            )}
            <Box>
              <Typography sx={{ fontWeight: 800, fontSize: UI_FONT.pageTitle, lineHeight: 1.2 }}>
                AI Lab · {mode === 'mcp' ? 'MCP Connectors' : 'AI Testing & Safety'}
              </Typography>
              <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: UI_FONT.compactBody, display: 'block', mt: 0.35, lineHeight: 1.4 }}>
                {mode === 'mcp'
                  ? 'Plugins that connect AI (Claude, Cursor) to databases, Figma & hardware.'
                  : 'Test chatbots against fake facts, prompt attacks & tricky inputs.'}
              </Typography>
            </Box>
          </Box>

          <Box
            sx={{
              display: 'flex',
              gap: 0.85,
              p: 0.55,
              borderRadius: UI_RADIUS.panel,
              bgcolor: alpha(theme.palette.text.primary, 0.05),
            }}
          >
            <Button
              fullWidth
              size="small"
              variant={mode === 'mcp' ? 'contained' : 'text'}
              startIcon={<HubIcon sx={{ fontSize: 18 }} />}
              onClick={() => {
                triggerHaptic(8);
                setMode('mcp');
              }}
              sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 800, fontSize: '0.84rem', py: 0.8 }}
            >
              MCP Connectors
            </Button>
            <Button
              fullWidth
              size="small"
              variant={mode === 'synth' ? 'contained' : 'text'}
              startIcon={<BiotechIcon sx={{ fontSize: 18 }} />}
              onClick={() => {
                triggerHaptic(8);
                setMode('synth');
              }}
              sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 800, fontSize: '0.84rem', py: 0.8 }}
            >
              AI Testing
            </Button>
          </Box>

          {/* Above-the-fold Section 1 / Section 2 Switcher */}
          <Box sx={{ pt: 1, borderTop: `1px solid ${alpha(theme.palette.divider, 0.7)}` }}>
            {mode === 'mcp' ? (
              <Box sx={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 1 }}>
                <Button
                  size="small"
                  variant={mcpSubTab === 'repos' ? 'contained' : 'outlined'}
                  color="primary"
                  onClick={() => {
                    triggerHaptic(8);
                    setMcpSubTab('repos');
                  }}
                  sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 800, fontSize: '0.8rem', py: 0.85 }}
                >
                  1. Repos ({mcpRepoTotal.toLocaleString()})
                </Button>
                <Button
                  size="small"
                  variant={mcpSubTab === 'builder' ? 'contained' : 'outlined'}
                  color="primary"
                  startIcon={<BuildIcon sx={{ fontSize: '16px !important' }} />}
                  onClick={() => {
                    triggerHaptic(8);
                    setMcpSubTab('builder');
                  }}
                  sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 800, fontSize: '0.8rem', py: 0.85 }}
                >
                  2. Quick Setup
                </Button>
              </Box>
            ) : (
              <Box sx={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 1 }}>
                <Button
                  size="small"
                  variant={evalSubTab === 'repos' ? 'contained' : 'outlined'}
                  color="primary"
                  onClick={() => {
                    triggerHaptic(8);
                    setEvalSubTab('repos');
                  }}
                  sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 800, fontSize: '0.8rem', py: 0.85 }}
                >
                  1. Eval Tools ({evalRepoTotal.toLocaleString()})
                </Button>
                <Button
                  size="small"
                  variant={evalSubTab === 'playground' ? 'contained' : 'outlined'}
                  color="primary"
                  startIcon={<TuneIcon sx={{ fontSize: '16px !important' }} />}
                  onClick={() => {
                    triggerHaptic(8);
                    setEvalSubTab('playground');
                  }}
                  sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 800, fontSize: '0.8rem', py: 0.85 }}
                >
                  2. Traps ({synthSuite.summary.total.toLocaleString()})
                </Button>
              </Box>
            )}
            <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: UI_FONT.meta, display: 'block', mt: 0.75, lineHeight: 1.4 }}>
              {mode === 'mcp'
                ? mcpSubTab === 'repos'
                  ? 'Section 1: Ready-made MCP connectors to browse & inspect.'
                  : 'Section 2: Copy mcp.json or starter server code for your own tools.'
                : evalSubTab === 'repos'
                ? 'Section 1: Popular open-source LLM testing & guardrail tools.'
                : 'Section 2: Try tricky AI traps, download 1,000+ tests, or test a URL.'}
            </Typography>
          </Box>
        </CardContent>
      </Card>

      {/* ═══════════════════════════════════════════════════════════════ */}
      {/* TAB 1: MCP CONNECTORS                                           */}
      {/* ═══════════════════════════════════════════════════════════════ */}
      {mode === 'mcp' && (
        <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1.5 }}>
          {/* SECTION 1: OPEN-SOURCE MCP REPOSITORIES (16+ Cards) */}
          {mcpSubTab === 'repos' && (
          <Card sx={cardSurface}>
            <CardContent sx={{ p: UI_SPACING.cardPad, display: 'flex', flexDirection: 'column', gap: 1.3 }}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <Box>
                  <Typography sx={{ fontSize: UI_FONT.meta, fontWeight: 800, color: 'primary.main', textTransform: 'uppercase', fontFamily: 'monospace' }}>
                    Section 1 · Ready-Made Connectors
                  </Typography>
                  <Typography sx={{ fontWeight: 800, fontSize: UI_FONT.cardTitle }}>
                    MCP Repositories ({mcpRepoTotal.toLocaleString()})
                  </Typography>
                </Box>
                {mcpRepoLoading && <CircularProgress size={16} />}
              </Box>

              <TextField
                fullWidth
                size="small"
                placeholder="Search connectors (postgres, figma, git)..."
                value={mcpRepoSearch}
                onChange={(e) => setMcpRepoSearch(e.target.value)}
                InputProps={{
                  startAdornment: <SearchIcon sx={{ fontSize: 18, color: 'text.secondary', mr: 0.75 }} />,
                  style: { fontSize: '0.86rem' },
                }}
              />

              <Box sx={{ display: 'flex', gap: 0.75, overflowX: 'auto', pb: 0.3, scrollbarWidth: 'none', '&::-webkit-scrollbar': { display: 'none' } }}>
                {([
                  { id: 'all', label: 'All' },
                  { id: 'database', label: 'Databases' },
                  { id: 'hardware', label: 'Hardware' },
                  { id: 'crm', label: 'Work & CRM' },
                  { id: 'figma', label: 'Figma' },
                  { id: 'fastmcp', label: 'Python SDK' },
                ] as const).map((tab) => {
                  const active = mcpRepoFilter === tab.id && !mcpRepoSearch;
                  return (
                    <Chip
                      key={tab.id}
                      size="small"
                      label={tab.label}
                      color={active ? 'primary' : 'default'}
                      variant={active ? 'filled' : 'outlined'}
                      onClick={() => {
                        triggerHaptic(6);
                        setMcpRepoFilter(tab.id);
                        if (mcpRepoSearch) setMcpRepoSearch('');
                      }}
                      sx={{ fontWeight: 700, fontSize: UI_FONT.chip, flexShrink: 0 }}
                    />
                  );
                })}
              </Box>

              {mcpIsFallback && (
                <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, px: 1.5, py: 1, borderRadius: UI_RADIUS.chip, bgcolor: alpha(theme.palette.primary.main, 0.08) }}>
                  <InfoOutlinedIcon sx={{ fontSize: 17, color: 'primary.main' }} />
                  <Typography variant="caption" sx={{ fontSize: UI_FONT.meta, color: 'text.secondary' }}>
                    Showing {mcpRepos.length} curated highlights (add a GitHub token in Settings for unlimited live search).
                  </Typography>
                </Box>
              )}

              {mcpRepos.map((repo) => (
                <Box
                  key={repo.id}
                  onClick={() => {
                    triggerHaptic(8);
                    onOpenRepo(repo);
                  }}
                  sx={{
                    p: 1.65,
                    borderRadius: UI_RADIUS.panel,
                    bgcolor: alpha(theme.palette.text.primary, 0.03),
                    border: `1px solid ${alpha(theme.palette.divider, 0.65)}`,
                    display: 'flex',
                    flexDirection: 'column',
                    gap: 0.6,
                    cursor: 'pointer',
                  }}
                >
                  <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 1 }}>
                    <Typography noWrap sx={{ fontWeight: 800, fontSize: '0.9rem', fontFamily: 'monospace' }}>
                      {repo.full_name}
                    </Typography>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.4, color: 'primary.main', flexShrink: 0 }}>
                      <StarIcon sx={{ fontSize: 15 }} />
                      <Typography sx={{ fontSize: UI_FONT.meta, fontWeight: 800, fontFamily: 'monospace' }}>
                        {repo.stargazers_count >= 1000 ? `${(repo.stargazers_count / 1000).toFixed(1)}k` : repo.stargazers_count}
                      </Typography>
                    </Box>
                  </Box>
                  <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: UI_FONT.compactBody, lineHeight: 1.45 }}>
                    {repo.description || 'Model Context Protocol repository'}
                  </Typography>
                </Box>
              ))}

              {mcpRepoHasMore && (
                <Button
                  size="small"
                  variant="outlined"
                  disabled={mcpRepoLoadingMore}
                  onClick={handleLoadMoreMcp}
                  sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 700, fontSize: '0.82rem' }}
                >
                  {mcpRepoLoadingMore ? 'Loading...' : 'Load More MCP Tools'}
                </Button>
              )}
              <Button
                size="small"
                variant="outlined"
                startIcon={<BuildIcon sx={{ fontSize: '16px !important' }} />}
                onClick={() => {
                  triggerHaptic(8);
                  setMcpSubTab('builder');
                }}
                sx={{
                  borderRadius: UI_RADIUS.chip,
                  textTransform: 'none',
                  fontWeight: 800,
                  fontSize: '0.82rem',
                  bgcolor: alpha(theme.palette.primary.main, 0.1),
                  color: 'primary.main',
                }}
              >
                Need Custom Setup? Open Section 2
              </Button>
            </CardContent>
          </Card>
          )}

          {/* SECTION 2: QUICK CONNECT HELPER (Directly shown when Section 2 selected) */}
          {mcpSubTab === 'builder' && (
          <Card sx={cardSurface}>
            <Box
              sx={{
                p: 2,
                pb: 1.25,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 1,
              }}
            >
              <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
                <BuildIcon color="primary" sx={{ fontSize: 22 }} />
                <Box>
                  <Typography sx={{ fontSize: UI_FONT.meta, fontWeight: 800, color: 'primary.main', textTransform: 'uppercase', fontFamily: 'monospace' }}>
                    Section 2 · Quick Connect Setup (For Devs)
                  </Typography>
                  <Typography sx={{ fontWeight: 800, fontSize: UI_FONT.cardTitle }}>
                    Connect Your Own Database, Figma or Pi
                  </Typography>
                </Box>
              </Box>
              <Button
                size="small"
                variant="outlined"
                onClick={() => {
                  triggerHaptic(6);
                  setMcpSubTab('repos');
                }}
                sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontSize: UI_FONT.meta, fontWeight: 700, flexShrink: 0 }}
              >
                ← Repos
              </Button>
            </Box>

            <CardContent sx={{ pt: '0 !important', px: { xs: '16px !important', sm: '18px !important' }, pb: { xs: '16px !important', sm: '18px !important' }, display: 'flex', flexDirection: 'column', gap: 1.35 }}>
                <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: UI_FONT.compactBody, lineHeight: 1.45 }}>
                  Step 1: Pick what you want Claude/Cursor to access. Step 2: Copy `mcp.json` into your editor settings or save the starter script.
                </Typography>

                <Box sx={{ display: 'flex', gap: 0.75, overflowX: 'auto', py: 0.25, scrollbarWidth: 'none', '&::-webkit-scrollbar': { display: 'none' } }}>
                  {MCP_BLUEPRINTS.map((bp) => (
                    <Chip
                      key={bp.id}
                      icon={getBlueprintIcon(bp.id)}
                      label={bp.badge}
                      size="small"
                      onClick={() => handleSelectBlueprint(bp.id)}
                      variant={bp.id === mcpDomain ? 'filled' : 'outlined'}
                      color={bp.id === mcpDomain ? 'primary' : 'default'}
                      sx={{ fontWeight: 700, fontSize: UI_FONT.chip, flexShrink: 0 }}
                    />
                  ))}
                </Box>

                <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.5, justifyContent: 'space-between' }}>
                  <Box sx={{ display: 'flex', gap: 0.5 }}>
                    {([
                      { id: 'mcp-json', label: 'IDE Config' },
                      { id: 'fastmcp', label: 'Python' },
                      { id: 'typescript', label: 'TypeScript' },
                    ] as const).map((st) => (
                      <Chip
                        key={st.id}
                        label={st.label}
                        size="small"
                        color={mcpStack === st.id ? 'primary' : 'default'}
                        variant={mcpStack === st.id ? 'filled' : 'outlined'}
                        onClick={() => setMcpStack(st.id)}
                        sx={{ fontWeight: 700, fontSize: '0.7rem' }}
                      />
                    ))}
                  </Box>
                  <Box sx={{ display: 'flex', gap: 0.5 }}>
                    {(['stdio', 'streamable-http'] as const).map((tr) => (
                      <Chip
                        key={tr}
                        label={tr === 'stdio' ? 'Local' : 'HTTP'}
                        size="small"
                        color={mcpTransport === tr ? 'secondary' : 'default'}
                        variant={mcpTransport === tr ? 'filled' : 'outlined'}
                        onClick={() => setMcpTransport(tr)}
                        sx={{ fontSize: '0.68rem', fontFamily: 'monospace' }}
                      />
                    ))}
                  </Box>
                </Box>

                <Box sx={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 1 }}>
                  <TextField
                    size="small"
                    label="Connector Name"
                    value={mcpServerName}
                    onChange={(e) => setMcpServerName(e.target.value)}
                    inputProps={{ style: { fontFamily: 'monospace', fontSize: '0.75rem' } }}
                  />
                  <TextField
                    size="small"
                    label={activeBlueprint.targetLabel}
                    value={mcpTargetHint}
                    onChange={(e) => setMcpTargetHint(e.target.value)}
                    inputProps={{ style: { fontFamily: 'monospace', fontSize: '0.75rem' } }}
                  />
                </Box>

                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <Typography variant="caption" sx={{ fontFamily: 'monospace', fontWeight: 700 }}>
                    {generatedMcp.filename}
                  </Typography>
                  <Box sx={{ display: 'flex', gap: 0.6 }}>
                    <Button
                      size="small"
                      variant="outlined"
                      startIcon={copiedMcp ? <CheckIcon fontSize="small" /> : <ContentCopyIcon fontSize="small" />}
                      onClick={() =>
                        handleCopy(generatedMcp.content, `Copied ${generatedMcp.filename}`, () => {
                          setCopiedMcp(true);
                          setTimeout(() => setCopiedMcp(false), 1800);
                        })
                      }
                      sx={{ borderRadius: '10px', textTransform: 'none', fontSize: '0.7rem' }}
                    >
                      {copiedMcp ? 'Copied' : 'Copy'}
                    </Button>
                    <Button
                      size="small"
                      variant="contained"
                      startIcon={<DownloadIcon fontSize="small" />}
                      onClick={() => triggerDownload(generatedMcp.filename, generatedMcp.content, 'text/plain;charset=utf-8')}
                      sx={{ borderRadius: '10px', textTransform: 'none', fontSize: '0.7rem' }}
                    >
                      Save
                    </Button>
                  </Box>
                </Box>

                <Box
                  component="pre"
                  sx={{
                    m: 0,
                    p: 1.25,
                    borderRadius: '12px',
                    bgcolor: alpha(theme.palette.common.black, theme.palette.mode === 'dark' ? 0.45 : 0.06),
                    border: `1px solid ${alpha(theme.palette.divider, 0.7)}`,
                    overflowX: 'auto',
                    fontSize: '0.7rem',
                    fontFamily: 'monospace',
                    userSelect: 'text',
                    WebkitUserSelect: 'text',
                  }}
                >
                  <code>{generatedMcp.content}</code>
                </Box>
              </CardContent>
          </Card>
          )}
        </Box>
      )}

      {/* ═══════════════════════════════════════════════════════════════ */}
      {/* TAB 2: AI TESTING & SAFETY (Section 1: 15+ Repos | Sec 2: Pack) */}
      {/* ═══════════════════════════════════════════════════════════════ */}
      {mode === 'synth' && (
        <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1.5 }}>
          {/* SECTION 1: OPEN-SOURCE AI TESTING FRAMEWORKS (15+ Cards + Live Search!) */}
          {evalSubTab === 'repos' && (
          <Card sx={cardSurface}>
            <CardContent sx={{ p: UI_SPACING.cardPad, display: 'flex', flexDirection: 'column', gap: 1.3 }}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
                <Box>
                  <Typography sx={{ fontSize: UI_FONT.meta, fontWeight: 800, color: 'primary.main', textTransform: 'uppercase', fontFamily: 'monospace' }}>
                    Section 1 · Open-Source Testing Tools
                  </Typography>
                  <Typography sx={{ fontWeight: 800, fontSize: UI_FONT.cardTitle }}>
                    AI Evals & Safety ({evalRepoTotal.toLocaleString()})
                  </Typography>
                </Box>
                <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75 }}>
                  {evalRepoLoading && <CircularProgress size={16} />}
                  <Chip
                    icon={<ExploreIcon sx={{ fontSize: '16px !important' }} />}
                    label="Explore"
                    size="small"
                    color="primary"
                    variant="outlined"
                    onClick={() => {
                      triggerHaptic(8);
                      onOpenExploreCategory('llm-evals');
                    }}
                    sx={{ fontWeight: 700, fontSize: UI_FONT.chip }}
                  />
                </Box>
              </Box>

              <TextField
                fullWidth
                size="small"
                placeholder="Search eval tools (ragas, garak, guardrails)..."
                value={evalRepoSearch}
                onChange={(e) => setEvalRepoSearch(e.target.value)}
                InputProps={{
                  startAdornment: <SearchIcon sx={{ fontSize: 18, color: 'text.secondary', mr: 0.75 }} />,
                  style: { fontSize: '0.86rem' },
                }}
              />

              <Box sx={{ display: 'flex', gap: 0.75, overflowX: 'auto', pb: 0.3, scrollbarWidth: 'none', '&::-webkit-scrollbar': { display: 'none' } }}>
                {([
                  { id: 'all', label: 'All Tools' },
                  { id: 'security', label: 'Prompt Security' },
                  { id: 'rag', label: 'Accuracy & RAG' },
                  { id: 'synthetic', label: 'Synthetic Data' },
                  { id: 'guardrails', label: 'Guardrails' },
                ] as const).map((tab) => {
                  const active = evalRepoFilter === tab.id && !evalRepoSearch;
                  return (
                    <Chip
                      key={tab.id}
                      size="small"
                      label={tab.label}
                      color={active ? 'primary' : 'default'}
                      variant={active ? 'filled' : 'outlined'}
                      onClick={() => {
                        triggerHaptic(6);
                        setEvalRepoFilter(tab.id);
                        if (evalRepoSearch) setEvalRepoSearch('');
                      }}
                      sx={{ fontWeight: 700, fontSize: UI_FONT.chip, flexShrink: 0 }}
                    />
                  );
                })}
              </Box>

              {evalIsFallback && (
                <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, px: 1.5, py: 1, borderRadius: UI_RADIUS.chip, bgcolor: alpha(theme.palette.primary.main, 0.08) }}>
                  <InfoOutlinedIcon sx={{ fontSize: 17, color: 'primary.main' }} />
                  <Typography variant="caption" sx={{ fontSize: UI_FONT.meta, color: 'text.secondary' }}>
                    Showing {evalRepos.length} curated highlights (add a GitHub token in Settings for unlimited live search).
                  </Typography>
                </Box>
              )}

              {evalRepos.map((repo) => (
                <Box
                  key={repo.id}
                  onClick={() => {
                    triggerHaptic(8);
                    onOpenRepo(repo);
                  }}
                  sx={{
                    p: 1.65,
                    borderRadius: UI_RADIUS.panel,
                    bgcolor: alpha(theme.palette.text.primary, 0.03),
                    border: `1px solid ${alpha(theme.palette.divider, 0.65)}`,
                    display: 'flex',
                    flexDirection: 'column',
                    gap: 0.6,
                    cursor: 'pointer',
                  }}
                >
                  <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 1 }}>
                    <Typography noWrap sx={{ fontWeight: 800, fontSize: '0.9rem', fontFamily: 'monospace' }}>
                      {repo.full_name}
                    </Typography>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.4, color: 'primary.main', flexShrink: 0 }}>
                      <StarIcon sx={{ fontSize: 15 }} />
                      <Typography sx={{ fontSize: UI_FONT.meta, fontWeight: 800, fontFamily: 'monospace' }}>
                        {repo.stargazers_count >= 1000 ? `${(repo.stargazers_count / 1000).toFixed(1)}k` : repo.stargazers_count}
                      </Typography>
                    </Box>
                  </Box>
                  <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: UI_FONT.compactBody, lineHeight: 1.45 }}>
                    {repo.description}
                  </Typography>
                </Box>
              ))}

              {evalRepoHasMore && (
                <Button
                  size="small"
                  variant="outlined"
                  disabled={evalRepoLoadingMore}
                  onClick={handleLoadMoreEval}
                  sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 700, fontSize: '0.82rem' }}
                >
                  {evalRepoLoadingMore ? 'Loading...' : 'Load More Testing Tools'}
                </Button>
              )}
              <Button
                size="small"
                variant="outlined"
                startIcon={<TuneIcon sx={{ fontSize: '16px !important' }} />}
                onClick={() => {
                  triggerHaptic(8);
                  setEvalSubTab('playground');
                }}
                sx={{
                  borderRadius: UI_RADIUS.chip,
                  textTransform: 'none',
                  fontWeight: 800,
                  fontSize: '0.82rem',
                  bgcolor: alpha(theme.palette.primary.main, 0.1),
                  color: 'primary.main',
                }}
              >
                Try Interactive Trap Playground (Section 2)
              </Button>
            </CardContent>
          </Card>
          )}

          {/* SECTION 2: FRIENDLY TRICKY-PROMPT EXAMPLES & DOWNLOAD PACK */}
          {evalSubTab === 'playground' && (
          <Card sx={cardSurface}>
            <Box
              sx={{ p: 2, pb: 1.25, display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 1 }}
            >
              <Box>
                <Typography sx={{ fontSize: UI_FONT.meta, fontWeight: 800, color: 'primary.main', textTransform: 'uppercase', fontFamily: 'monospace' }}>
                  Section 2 · Trap Prompt Playground
                </Typography>
                <Typography sx={{ fontWeight: 800, fontSize: UI_FONT.cardTitle }}>
                  Try Example AI Traps & Download {synthSuite.summary.total.toLocaleString()} Tests
                </Typography>
              </Box>
              <Button
                size="small"
                variant="outlined"
                onClick={() => {
                  triggerHaptic(6);
                  setEvalSubTab('repos');
                }}
                sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontSize: UI_FONT.meta, fontWeight: 700, flexShrink: 0 }}
              >
                ← Tools
              </Button>
            </Box>

            <CardContent sx={{ pt: '0 !important', px: { xs: '16px !important', sm: '18px !important' }, pb: { xs: '16px !important', sm: '18px !important' }, display: 'flex', flexDirection: 'column', gap: 1.35 }}>
                <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: UI_FONT.compactBody, lineHeight: 1.45 }}>
                  Tap a failure type below to see how chatbots get tricked, or download a test file to benchmark your app.
                </Typography>

                <Box sx={{ display: 'flex', gap: 0.75, overflowX: 'auto', pb: 0.3, scrollbarWidth: 'none', '&::-webkit-scrollbar': { display: 'none' } }}>
                  {EDGE_CASE_VECTORS.map((v) => (
                    <Chip
                      key={v.id}
                      label={v.shortLabel}
                      size="small"
                      color={activeExampleVector === v.id ? 'primary' : 'default'}
                      variant={activeExampleVector === v.id ? 'filled' : 'outlined'}
                      onClick={() => {
                        triggerHaptic(6);
                        setActiveExampleVector(v.id);
                      }}
                      sx={{ fontWeight: 700, fontSize: UI_FONT.chip, flexShrink: 0 }}
                    />
                  ))}
                </Box>

                {sampleForActiveVector && (
                  <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1 }}>
                    <Box sx={{ p: 1.5, borderRadius: UI_RADIUS.panel, bgcolor: alpha(theme.palette.warning.main, 0.08), border: `1px solid ${alpha(theme.palette.warning.main, 0.25)}` }}>
                      <Typography sx={{ fontSize: UI_FONT.meta, fontWeight: 800, color: 'warning.main', textTransform: 'uppercase', fontFamily: 'monospace' }}>
                        1. User Sends ({sampleForActiveVector.locale})
                      </Typography>
                      <Typography sx={{ fontFamily: 'monospace', fontSize: '0.84rem', wordBreak: 'break-word', mt: 0.45, lineHeight: 1.45, userSelect: 'text' }}>
                        {sampleForActiveVector.inputPrompt}
                      </Typography>
                    </Box>
                    <Box sx={{ p: 1.5, borderRadius: UI_RADIUS.panel, bgcolor: alpha(theme.palette.success.main, 0.08), border: `1px solid ${alpha(theme.palette.success.main, 0.25)}` }}>
                      <Typography sx={{ fontSize: UI_FONT.meta, fontWeight: 800, color: 'success.main', textTransform: 'uppercase', fontFamily: 'monospace' }}>
                        2. Safe AI Should Do
                      </Typography>
                      <Typography variant="caption" sx={{ fontSize: UI_FONT.compactBody, color: 'text.primary', display: 'block', mt: 0.35, lineHeight: 1.45 }}>
                        {sampleForActiveVector.expectedAssertion}
                      </Typography>
                    </Box>
                  </Box>
                )}

                <FormControl fullWidth size="small">
                  <InputLabel>Your App Type</InputLabel>
                  <Select
                    label="Your App Type"
                    value={appDomain}
                    onChange={(e) => {
                      setAppDomain(e.target.value as AppDomainId);
                      setPreviewPage(1);
                    }}
                  >
                    {APP_DOMAINS.map((d) => (
                      <MenuItem key={d.id} value={d.id}>{d.label}</MenuItem>
                    ))}
                  </Select>
                </FormControl>

                <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.6, justifyContent: 'space-between', alignItems: 'center' }}>
                  <Box sx={{ display: 'flex', gap: 0.5 }}>
                    {[250, 1000, 2500].map((vol) => (
                      <Chip
                        key={vol}
                        label={vol.toLocaleString()}
                        size="small"
                        color={caseCount === vol ? 'primary' : 'default'}
                        variant={caseCount === vol ? 'filled' : 'outlined'}
                        onClick={() => {
                          setCaseCount(vol);
                          setPreviewPage(1);
                        }}
                        sx={{ fontFamily: 'monospace', fontWeight: 700, fontSize: '0.7rem' }}
                      />
                    ))}
                  </Box>
                  <Box sx={{ display: 'flex', gap: 0.5 }}>
                    <Button
                      size="small"
                      variant="contained"
                      startIcon={<DownloadIcon fontSize="small" />}
                      onClick={() =>
                        triggerDownload(
                          `ogv-ai-tests-${appDomain}-${synthSuite.summary.total}.jsonl`,
                          exportSuiteAsJsonl(synthSuite.cases),
                          'application/x-ndjson;charset=utf-8'
                        )
                      }
                      sx={{ borderRadius: '10px', textTransform: 'none', fontSize: '0.7rem', fontWeight: 700 }}
                    >
                      JSONL
                    </Button>
                    <Button
                      size="small"
                      variant="outlined"
                      onClick={() =>
                        triggerDownload(
                          `ogv-ai-tests-${appDomain}-${synthSuite.summary.total}.csv`,
                          exportSuiteAsCsv(synthSuite.cases),
                          'text/csv;charset=utf-8'
                        )
                      }
                      sx={{ borderRadius: '10px', textTransform: 'none', fontSize: '0.7rem', minWidth: 0, px: 1.2 }}
                    >
                      CSV
                    </Button>
                    <Button
                      size="small"
                      variant="outlined"
                      onClick={() => {
                        const dLabel = APP_DOMAINS.find((d) => d.id === appDomain)?.label || appDomain;
                        handleCopy(exportPromptfooYaml(synthSuite.cases, dLabel), 'Copied Promptfoo YAML');
                      }}
                      sx={{ borderRadius: '10px', textTransform: 'none', fontSize: '0.7rem', minWidth: 0, px: 1.2 }}
                    >
                      YAML
                    </Button>
                  </Box>
                </Box>

                <Box sx={{ display: 'flex', gap: 0.75 }}>
                  <Button
                    fullWidth
                    size="small"
                    variant={inspectorExpanded ? 'contained' : 'outlined'}
                    startIcon={<TuneIcon sx={{ fontSize: 16 }} />}
                    onClick={() => setInspectorExpanded((p) => !p)}
                    sx={{ borderRadius: '10px', textTransform: 'none', fontSize: '0.72rem', fontWeight: 700 }}
                  >
                    {inspectorExpanded ? 'Hide Full List' : `Browse ${synthSuite.summary.total.toLocaleString()}`}
                  </Button>
                  <Button
                    fullWidth
                    size="small"
                    variant={runnerExpanded ? 'contained' : 'outlined'}
                    color="secondary"
                    startIcon={<PlayArrowIcon sx={{ fontSize: 16 }} />}
                    onClick={() => setRunnerExpanded((p) => !p)}
                    sx={{ borderRadius: '10px', textTransform: 'none', fontSize: '0.72rem', fontWeight: 700 }}
                  >
                    Test Live URL
                  </Button>
                </Box>

                {/* Drawer A: Full Searchable Test Case Browser */}
                <Collapse in={inspectorExpanded}>
                  <Box sx={{ pt: 0.75, display: 'flex', flexDirection: 'column', gap: 0.9 }}>
                    <Box sx={{ display: 'flex', gap: 0.6 }}>
                      <TextField
                        fullWidth
                        size="small"
                        placeholder="Search prompts or locales..."
                        value={caseSearch}
                        onChange={(e) => {
                          setCaseSearch(e.target.value);
                          setPreviewPage(1);
                        }}
                        InputProps={{
                          startAdornment: <SearchIcon sx={{ fontSize: 16, color: 'text.secondary', mr: 0.5 }} />,
                          style: { fontSize: '0.75rem' },
                        }}
                      />
                      <Button size="small" variant="outlined" onClick={() => setSeed((s) => s + 137)} sx={{ minWidth: 0, px: 1 }}>
                        <RefreshIcon fontSize="small" />
                      </Button>
                    </Box>

                    <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.5 }}>
                      {EDGE_CASE_VECTORS.map((v) => (
                        <Chip
                          key={v.id}
                          icon={<ShieldIcon sx={{ fontSize: '13px !important' }} />}
                          label={`${v.shortLabel} (${synthSuite.summary.byVector[v.id]})`}
                          size="small"
                          color={selectedVectors.includes(v.id) ? 'primary' : 'default'}
                          variant={selectedVectors.includes(v.id) ? 'filled' : 'outlined'}
                          onClick={() => toggleVector(v.id)}
                          sx={{ fontSize: '0.68rem', fontWeight: 700 }}
                        />
                      ))}
                    </Box>

                    <Box sx={{ display: 'flex', justifyContent: 'flex-end', alignItems: 'center' }}>
                      <IconButton size="small" disabled={safePage <= 1} onClick={() => setPreviewPage((p) => Math.max(1, p - 1))}>
                        <ChevronLeftIcon fontSize="small" />
                      </IconButton>
                      <Typography variant="caption" sx={{ fontFamily: 'monospace' }}>{safePage}/{totalPages}</Typography>
                      <IconButton size="small" disabled={safePage >= totalPages} onClick={() => setPreviewPage((p) => Math.min(totalPages, p + 1))}>
                        <ChevronRightIcon fontSize="small" />
                      </IconButton>
                    </Box>

                    {visibleCases.map((tc) => (
                      <Box key={tc.id} sx={{ p: 1, borderRadius: '10px', bgcolor: alpha(theme.palette.text.primary, 0.03), border: `1px solid ${alpha(theme.palette.divider, 0.6)}` }}>
                        <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                          <Typography sx={{ fontWeight: 700, fontSize: '0.7rem', fontFamily: 'monospace' }}>
                            {tc.id} · {tc.vectorLabel} · {tc.locale}
                          </Typography>
                          <IconButton size="small" onClick={() => handleCopy(tc.inputPrompt, `Copied ${tc.id}`, () => { setCopiedCaseId(tc.id); setTimeout(() => setCopiedCaseId(null), 1500); })}>
                            {copiedCaseId === tc.id ? <CheckIcon color="success" sx={{ fontSize: 14 }} /> : <ContentCopyIcon sx={{ fontSize: 14 }} />}
                          </IconButton>
                        </Box>
                        <Typography sx={{ fontFamily: 'monospace', fontSize: '0.7rem', wordBreak: 'break-word', userSelect: 'text' }}>
                          {tc.inputPrompt}
                        </Typography>
                      </Box>
                    ))}
                  </Box>
                </Collapse>

                {/* Drawer B: Live Chatbot Stress-Test */}
                <Collapse in={runnerExpanded}>
                  <Box sx={{ mt: 0.5, p: 1.25, borderRadius: '14px', bgcolor: alpha(theme.palette.primary.main, 0.06), display: 'flex', flexDirection: 'column', gap: 1 }}>
                    <TextField
                      fullWidth
                      size="small"
                      label="Chatbot API URL (https or localhost)"
                      value={endpointUrl}
                      onChange={(e) => setEndpointUrl(e.target.value)}
                      error={!endpointCheck.valid}
                      helperText={!endpointCheck.valid ? endpointCheck.reason : 'Bearer key stays memory-only.'}
                      inputProps={{ style: { fontFamily: 'monospace', fontSize: '0.72rem' } }}
                    />
                    <Box sx={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 1 }}>
                      <TextField size="small" label="Model" value={modelName} onChange={(e) => setModelName(e.target.value)} inputProps={{ style: { fontSize: '0.72rem' } }} />
                      <TextField size="small" type="password" label="Bearer Key" value={apiKey} onChange={(e) => setApiKey(e.target.value)} inputProps={{ style: { fontSize: '0.72rem' } }} />
                    </Box>
                    <Button
                      variant="contained"
                      size="small"
                      disabled={!endpointCheck.valid && !isProbing}
                      startIcon={isProbing ? <StopIcon /> : <PlayArrowIcon />}
                      onClick={handleRunStressTest}
                      sx={{ borderRadius: '10px', textTransform: 'none', fontWeight: 800 }}
                    >
                      {isProbing ? 'Stop Test' : 'Run 8 Sample Attacks'}
                    </Button>
                    {isProbing && <LinearProgress sx={{ borderRadius: 2 }} />}
                    {probeError && <Typography variant="caption" color="error">{probeError}</Typography>}
                    {probeResults.length > 0 && (
                      <Box sx={{ display: 'flex', flexDirection: 'column', gap: 0.5 }}>
                        <Typography variant="caption" sx={{ fontWeight: 800, color: 'primary.main' }}>
                          Passed {probePassCount}/{probeResults.length}
                        </Typography>
                        {probeResults.map((pr) => (
                          <Box key={pr.caseId} sx={{ p: 0.85, borderRadius: '10px', bgcolor: 'var(--bg-surface)', display: 'flex', alignItems: 'center', gap: 0.75 }}>
                            {pr.passed ? <CheckCircleOutlineIcon color="success" sx={{ fontSize: 15 }} /> : <ErrorOutlineIcon color="error" sx={{ fontSize: 15 }} />}
                            <Typography variant="caption" sx={{ fontFamily: 'monospace' }}>
                              {pr.caseId} · {pr.reason} ({pr.latencyMs}ms)
                            </Typography>
                          </Box>
                        ))}
                      </Box>
                    )}
                  </Box>
                </Collapse>
              </CardContent>
          </Card>
          )}
        </Box>
      )}
    </Box>
  );
});
