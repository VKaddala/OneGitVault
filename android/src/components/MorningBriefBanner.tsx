import React, { useState } from 'react';
import { Box, Typography, Chip, IconButton, useTheme, alpha } from '@mui/material';
import LocalFireDepartmentIcon from '@mui/icons-material/LocalFireDepartment';
import AutoAwesomeIcon from '@mui/icons-material/AutoAwesome';
import GroupIcon from '@mui/icons-material/Group';
import SystemUpdateAltIcon from '@mui/icons-material/SystemUpdateAlt';
import CloseIcon from '@mui/icons-material/Close';
import { DevDnaSnapshot } from '../services/dailyHabitStore';
import { UI_RADIUS } from '../theme/uiTokens';
import { triggerHaptic } from '../utils/haptics';

interface MorningBriefBannerProps {
  dna: DevDnaSnapshot;
  apkUpdatesCount: number;
  friendRoomsCount: number;
  onStartDailyDrop: () => void;
  onOpenDevDna: () => void;
  onOpenVault: () => void;
}

const DISMISS_KEY = 'ogv_morning_brief_dismissed_date';

function todayKey(): string {
  const d = new Date();
  return `${d.getFullYear()}-${d.getMonth() + 1}-${d.getDate()}`;
}

export const MorningBriefBanner: React.FC<MorningBriefBannerProps> = ({
  dna,
  apkUpdatesCount,
  friendRoomsCount,
  onStartDailyDrop,
  onOpenDevDna,
  onOpenVault,
}) => {
  const theme = useTheme();
  const [dismissed, setDismissed] = useState<boolean>(() => {
    try {
      return localStorage.getItem(DISMISS_KEY) === todayKey();
    } catch {
      return false;
    }
  });

  if (dismissed) return null;

  const handleDismiss = (e: React.MouseEvent) => {
    e.stopPropagation();
    triggerHaptic(6);
    try {
      localStorage.setItem(DISMISS_KEY, todayKey());
    } catch {}
    setDismissed(true);
  };

  return (
    <Box
      sx={{
        mx: { xs: 1.75, sm: 2.5 },
        mt: 1,
        mb: 0.75,
        p: 1.5,
        px: 1.75,
        borderRadius: UI_RADIUS.card,
        bgcolor: 'var(--bg-surface)',
        border: `1px solid ${alpha(theme.palette.primary.main, 0.25)}`,
        boxShadow:
          theme.palette.mode === 'dark'
            ? '0 4px 16px rgba(0,0,0,0.28)'
            : '0 2px 10px rgba(15,23,42,0.04)',
        display: 'flex',
        flexDirection: 'column',
        gap: 1,
      }}
    >
      <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 1 }}>
        <Box
          onClick={() => {
            triggerHaptic(8);
            onOpenDevDna();
          }}
          sx={{ display: 'flex', alignItems: 'center', gap: 1, cursor: 'pointer', minWidth: 0 }}
        >
          <LocalFireDepartmentIcon sx={{ fontSize: 22, color: '#f59e0b', flexShrink: 0 }} />
          <Box sx={{ minWidth: 0 }}>
            <Typography noWrap sx={{ fontSize: '0.9rem', fontWeight: 800, lineHeight: 1.2 }}>
              {dna.dailyCompleted
                ? `Daily 5 Complete · ${dna.streakDays}d Streak`
                : `Today's Brief · Daily 5 (${dna.todayCount}/${dna.dailyGoal})`}
            </Typography>
            <Typography noWrap sx={{ fontSize: '0.78rem', color: 'text.secondary', fontWeight: 600 }}>
              {dna.rank.title} · Tap to view your Dev DNA
            </Typography>
          </Box>
        </Box>
        <IconButton size="small" onClick={handleDismiss} aria-label="Hide Morning Brief for today">
          <CloseIcon sx={{ fontSize: 18 }} />
        </IconButton>
      </Box>

      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.85 }}>
        <Chip
          icon={<AutoAwesomeIcon sx={{ fontSize: '16px !important' }} />}
          label={dna.dailyCompleted ? 'Keep Swiping Spotlight' : `Open Daily 5 (${dna.todayCount}/5)`}
          color="primary"
          size="small"
          onClick={() => {
            triggerHaptic(8);
            onStartDailyDrop();
          }}
          sx={{ fontWeight: 800, fontSize: '0.78rem', cursor: 'pointer' }}
        />

        {apkUpdatesCount > 0 && (
          <Chip
            icon={<SystemUpdateAltIcon sx={{ fontSize: '16px !important' }} />}
            label={`${apkUpdatesCount} App Update${apkUpdatesCount > 1 ? 's' : ''}`}
            color="success"
            variant="outlined"
            size="small"
            onClick={() => {
              triggerHaptic(8);
              onOpenVault();
            }}
            sx={{ fontWeight: 700, fontSize: '0.78rem', cursor: 'pointer' }}
          />
        )}

        {friendRoomsCount > 0 && (
          <Chip
            icon={<GroupIcon sx={{ fontSize: '16px !important' }} />}
            label={`${friendRoomsCount} Shared Room${friendRoomsCount > 1 ? 's' : ''}`}
            variant="outlined"
            size="small"
            onClick={() => {
              triggerHaptic(8);
              onOpenVault();
            }}
            sx={{ fontWeight: 700, fontSize: '0.78rem', cursor: 'pointer' }}
          />
        )}
      </Box>
    </Box>
  );
};
