import { Theme, alpha } from '@mui/material';

/**
 * Shared design tokens ensuring uniform radii, readable typography,
 * and consistent card/pill spacing across all Android views.
 */
export const UI_RADIUS = {
  card: '20px',
  panel: '16px',
  pill: '14px',
  chip: '12px',
} as const;

export const UI_SPACING = {
  pageX: { xs: 1.75, sm: 2.5 },
  sectionGap: 1.75,
  cardPad: { xs: '16px !important', sm: '18px !important' },
  compactPad: 1.75,
} as const;

export const UI_FONT = {
  pageTitle: '1.08rem',
  cardTitle: '1rem',
  compactTitle: '0.94rem',
  body: '0.88rem',
  compactBody: '0.82rem',
  meta: '0.78rem',
  badge: '0.75rem',
  chip: '0.8rem',
} as const;

export function getUniformCardSx(theme: Theme) {
  return {
    borderRadius: UI_RADIUS.card,
    bgcolor: 'var(--bg-surface)',
    border: `1px solid ${alpha(theme.palette.divider, 0.85)}`,
    boxShadow:
      theme.palette.mode === 'dark'
        ? '0 6px 22px rgba(0, 0, 0, 0.34)'
        : '0 4px 16px rgba(15, 23, 42, 0.05)',
  };
}
