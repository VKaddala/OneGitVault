import { Repository } from '../types';

const HABIT_STORAGE_KEY = 'ogv_daily_habit_v1';
export const DAILY_GOAL = 5;

export interface BuilderRankInfo {
  title: string;
  minScore: number;
  nextTitle?: string;
  nextTarget?: number;
}

const RANKS: BuilderRankInfo[] = [
  { title: 'Repo Scout', minScore: 0, nextTitle: 'Stack Tinkerer', nextTarget: 5 },
  { title: 'Stack Tinkerer', minScore: 5, nextTitle: 'Open Source Navigator', nextTarget: 20 },
  { title: 'Open Source Navigator', minScore: 20, nextTitle: 'System Architect', nextTarget: 50 },
  { title: 'System Architect', minScore: 50, nextTitle: 'Vault Legend', nextTarget: 120 },
  { title: 'Vault Legend', minScore: 120 },
];

export interface DailyHabitState {
  streakDays: number;
  bestStreak: number;
  lastGoalCompletedDate: string;
  lastActiveDate: string;
  todayDate: string;
  todayReviewedKeys: string[];
  totalReviewed: number;
  totalSaved: number;
  totalCoWatched: number;
  langCounts: Record<string, number>;
}

export interface DevDnaSnapshot {
  streakDays: number;
  bestStreak: number;
  todayCount: number;
  dailyGoal: number;
  dailyCompleted: boolean;
  totalReviewed: number;
  totalSaved: number;
  totalCoWatched: number;
  rank: BuilderRankInfo;
  progressPct: number;
  topLanguages: string[];
  personaHeadline: string;
}

function getLocalDateKey(date: Date = new Date()): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function getYesterdayKey(todayKey: string): string {
  const [y, m, d] = todayKey.split('-').map(Number);
  const dt = new Date(y, m - 1, d);
  dt.setDate(dt.getDate() - 1);
  return getLocalDateKey(dt);
}

function createEmptyState(today: string = getLocalDateKey()): DailyHabitState {
  return {
    streakDays: 0,
    bestStreak: 0,
    lastGoalCompletedDate: '',
    lastActiveDate: '',
    todayDate: today,
    todayReviewedKeys: [],
    totalReviewed: 0,
    totalSaved: 0,
    totalCoWatched: 0,
    langCounts: {},
  };
}

function loadRawState(): DailyHabitState {
  const today = getLocalDateKey();
  try {
    const raw = localStorage.getItem(HABIT_STORAGE_KEY);
    if (!raw) return createEmptyState(today);
    const parsed = JSON.parse(raw);
    const base: DailyHabitState = {
      ...createEmptyState(today),
      ...parsed,
      todayReviewedKeys: Array.isArray(parsed?.todayReviewedKeys) ? parsed.todayReviewedKeys : [],
      langCounts:
        parsed?.langCounts && typeof parsed.langCounts === 'object' && !Array.isArray(parsed.langCounts)
          ? parsed.langCounts
          : {},
    };

    // Roll over daily picks cleanly at local midnight without breaking yesterday's streak
    if (base.todayDate !== today) {
      const yesterday = getYesterdayKey(today);
      const keepStreak = base.lastGoalCompletedDate === today || base.lastGoalCompletedDate === yesterday;
      return {
        ...base,
        todayDate: today,
        todayReviewedKeys: [],
        streakDays: keepStreak ? base.streakDays : 0,
      };
    }
    return base;
  } catch {
    return createEmptyState(today);
  }
}

function persistState(state: DailyHabitState): void {
  try {
    localStorage.setItem(HABIT_STORAGE_KEY, JSON.stringify(state));
  } catch {}
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('ogv_habit_updated'));
  }
}

function computeRank(score: number): { rank: BuilderRankInfo; progressPct: number } {
  let active = RANKS[0];
  for (const r of RANKS) {
    if (score >= r.minScore) active = r;
  }
  if (!active.nextTarget) return { rank: active, progressPct: 100 };
  const span = Math.max(1, active.nextTarget - active.minScore);
  const progressPct = Math.min(100, Math.max(0, Math.round(((score - active.minScore) / span) * 100)));
  return { rank: active, progressPct };
}

export function getDevDnaSnapshot(): DevDnaSnapshot {
  const s = loadRawState();
  const topLanguages = Object.entries(s.langCounts)
    .sort((a, b) => b[1] - a[1])
    .slice(0, 3)
    .map(([lang]) => lang);
  const { rank, progressPct } = computeRank(s.totalReviewed + s.totalSaved * 2 + s.totalCoWatched * 3);
  const personaHeadline =
    topLanguages.length >= 2
      ? `${topLanguages[0]} & ${topLanguages[1]} Builder`
      : topLanguages.length === 1
      ? `${topLanguages[0]} Explorer`
      : 'Open-Source Explorer';

  return {
    streakDays: s.streakDays,
    bestStreak: s.bestStreak,
    todayCount: Math.min(DAILY_GOAL, s.todayReviewedKeys.length),
    dailyGoal: DAILY_GOAL,
    dailyCompleted: s.todayReviewedKeys.length >= DAILY_GOAL,
    totalReviewed: s.totalReviewed,
    totalSaved: s.totalSaved,
    totalCoWatched: s.totalCoWatched,
    rank,
    progressPct,
    topLanguages,
    personaHeadline,
  };
}

/**
 * Records a reviewed/discovered repo toward today's Daily 5 challenge.
 * Returns { completedJustNow, snapshot }.
 */
export function recordDailyRepoEngagement(
  repo: Pick<Repository, 'full_name' | 'language'>,
  kind: 'view' | 'save' | 'cowatch' = 'view'
): { completedJustNow: boolean; snapshot: DevDnaSnapshot } {
  const state = loadRawState();
  const today = state.todayDate;
  const key = (repo.full_name || '').trim().toLowerCase();
  let changed = false;
  let completedJustNow = false;

  if (key && !state.todayReviewedKeys.includes(key)) {
    state.todayReviewedKeys = [...state.todayReviewedKeys, key];
    state.totalReviewed += 1;
    changed = true;
  }

  if (kind === 'save') {
    state.totalSaved += 1;
    changed = true;
  } else if (kind === 'cowatch') {
    state.totalCoWatched += 1;
    changed = true;
  }

  if (repo.language) {
    state.langCounts[repo.language] = (state.langCounts[repo.language] || 0) + (kind === 'view' ? 1 : 2);
    changed = true;
  }

  state.lastActiveDate = today;

  // Award Daily Streak increment the moment today reaches DAILY_GOAL (5/5)
  if (state.todayReviewedKeys.length >= DAILY_GOAL && state.lastGoalCompletedDate !== today) {
    const yesterday = getYesterdayKey(today);
    state.streakDays = state.lastGoalCompletedDate === yesterday ? state.streakDays + 1 : 1;
    state.bestStreak = Math.max(state.bestStreak, state.streakDays);
    state.lastGoalCompletedDate = today;
    completedJustNow = true;
    changed = true;
  }

  if (changed) {
    persistState(state);
  }
  return { completedJustNow, snapshot: getDevDnaSnapshot() };
}

export function buildDevDnaShareText(dna: DevDnaSnapshot): string {
  const langs = dna.topLanguages.length > 0 ? dna.topLanguages.join(' · ') : 'Open Source';
  return [
    `My OneGitVault Dev DNA`,
    `Rank: ${dna.rank.title} (${dna.personaHeadline})`,
    `Daily Streak: ${dna.streakDays}d (Best: ${dna.bestStreak}d)`,
    `Stack: ${langs}`,
    `Explored: ${dna.totalReviewed} repos · Saved: ${dna.totalSaved} · Co-Watched: ${dna.totalCoWatched}`,
  ].join('\n');
}
