import React from 'react';
import {
  Dialog,
  DialogContent,
  Box,
  Typography,
  Button,
  Chip,
  LinearProgress,
  IconButton,
  useTheme,
  alpha,
} from '@mui/material';
import CloseIcon from '@mui/icons-material/Close';
import LocalFireDepartmentIcon from '@mui/icons-material/LocalFireDepartment';
import AutoAwesomeIcon from '@mui/icons-material/AutoAwesome';
import ShareIcon from '@mui/icons-material/Share';
import RocketLaunchIcon from '@mui/icons-material/RocketLaunch';
import { DevDnaSnapshot, buildDevDnaShareText } from '../services/dailyHabitStore';
import { shareProject } from '../services/shareHelper';
import { UI_RADIUS } from '../theme/uiTokens';
import { triggerHaptic } from '../utils/haptics';

interface DevDnaDialogProps {
  open: boolean;
  onClose: () => void;
  dna: DevDnaSnapshot;
  onStartDailyDrop?: () => void;
  onShareMessage?: (msg: string) => void;
}

export const DevDnaDialog: React.FC<DevDnaDialogProps> = ({
  open,
  onClose,
  dna,
  onStartDailyDrop,
  onShareMessage,
}) => {
  const theme = useTheme();

  const handleShare = async () => {
    triggerHaptic(12);
    const summary = buildDevDnaShareText(dna);
    const status = await shareProject(
      `OneGitVault Dev DNA · ${dna.rank.title}`,
      summary,
      'https://vkaddala.github.io/OneGitVault/'
    );
    if (status === 'copied') {
      onShareMessage?.('Copied your Dev DNA summary');
    }
  };

  return (
    <Dialog
      open={open}
      onClose={onClose}
      fullWidth
      maxWidth="xs"
      PaperProps={{
        sx: {
          borderRadius: UI_RADIUS.card,
          overflow: 'hidden',
        },
      }}
    >
      <DialogContent sx={{ p: '20px !important', display: 'flex', flexDirection: 'column', gap: 2 }}>
        {/* Header */}
        <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
            <Box
              sx={{
                width: 44,
                height: 44,
                borderRadius: UI_RADIUS.panel,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                bgcolor: alpha(theme.palette.primary.main, 0.14),
                color: 'primary.main',
              }}
            >
              <AutoAwesomeIcon sx={{ fontSize: 24 }} />
            </Box>
            <Box>
              <Typography sx={{ fontSize: '0.8rem', fontWeight: 800, color: 'primary.main', textTransform: 'uppercase' }}>
                Your Dev DNA
              </Typography>
              <Typography sx={{ fontSize: '1.1rem', fontWeight: 800, lineHeight: 1.2 }}>
                {dna.rank.title}
              </Typography>
            </Box>
          </Box>
          <IconButton onClick={onClose} size="small" aria-label="Close Dev DNA">
            <CloseIcon />
          </IconButton>
        </Box>

        {/* Persona & Stack Signature */}
        <Box
          sx={{
            p: 2,
            borderRadius: UI_RADIUS.panel,
            bgcolor: alpha(theme.palette.primary.main, theme.palette.mode === 'dark' ? 0.14 : 0.08),
            border: `1px solid ${alpha(theme.palette.primary.main, 0.28)}`,
            display: 'flex',
            flexDirection: 'column',
            gap: 1.1,
          }}
        >
          <Typography sx={{ fontSize: '0.96rem', fontWeight: 800 }}>
            {dna.personaHeadline}
          </Typography>
          {dna.topLanguages.length > 0 && (
            <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.75 }}>
              {dna.topLanguages.map((lang) => (
                <Chip key={lang} label={lang} color="primary" size="small" />
              ))}
            </Box>
          )}
          <Box>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', mb: 0.6 }}>
              <Typography sx={{ fontSize: '0.8rem', color: 'text.secondary', fontWeight: 700 }}>
                {dna.rank.nextTitle ? `Next: ${dna.rank.nextTitle}` : 'Top Rank Unlocked'}
              </Typography>
              <Typography sx={{ fontSize: '0.8rem', color: 'primary.main', fontWeight: 800 }}>
                {dna.progressPct}%
              </Typography>
            </Box>
            <LinearProgress
              variant="determinate"
              value={dna.progressPct}
              sx={{ height: 8, borderRadius: 4 }}
            />
          </Box>
        </Box>

        {/* Daily 5 Streak Card */}
        <Box
          sx={{
            p: 2,
            borderRadius: UI_RADIUS.panel,
            bgcolor: alpha('#f59e0b', theme.palette.mode === 'dark' ? 0.12 : 0.09),
            border: `1px solid ${alpha('#f59e0b', 0.3)}`,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 1.5,
          }}
        >
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
            <LocalFireDepartmentIcon sx={{ color: '#f59e0b', fontSize: 32 }} />
            <Box>
              <Typography sx={{ fontSize: '0.98rem', fontWeight: 800 }}>
                {dna.streakDays} Day Streak
              </Typography>
              <Typography sx={{ fontSize: '0.8rem', color: 'text.secondary' }}>
                Today: {dna.todayCount}/{dna.dailyGoal} repos · Best: {dna.bestStreak}d
              </Typography>
            </Box>
          </Box>
        </Box>

        {/* Core Counters */}
        <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 1 }}>
          {[
            { label: 'Explored', value: dna.totalReviewed },
            { label: 'Saved', value: dna.totalSaved },
            { label: 'Co-Watched', value: dna.totalCoWatched },
          ].map((stat) => (
            <Box
              key={stat.label}
              sx={{
                p: 1.5,
                textAlign: 'center',
                borderRadius: UI_RADIUS.panel,
                bgcolor: alpha(theme.palette.text.primary, 0.04),
                border: `1px solid ${alpha(theme.palette.divider, 0.7)}`,
              }}
            >
              <Typography sx={{ fontSize: '1.15rem', fontWeight: 800 }}>
                {stat.value}
              </Typography>
              <Typography sx={{ fontSize: '0.76rem', color: 'text.secondary', fontWeight: 700 }}>
                {stat.label}
              </Typography>
            </Box>
          ))}
        </Box>

        {/* Action Buttons */}
        <Box sx={{ display: 'flex', gap: 1 }}>
          {!dna.dailyCompleted && onStartDailyDrop && (
            <Button
              fullWidth
              variant="contained"
              startIcon={<RocketLaunchIcon />}
              onClick={() => {
                onClose();
                onStartDailyDrop();
              }}
            >
              Finish Daily 5
            </Button>
          )}
          <Button
            fullWidth
            variant={dna.dailyCompleted || !onStartDailyDrop ? 'contained' : 'outlined'}
            startIcon={<ShareIcon />}
            onClick={handleShare}
          >
            Share Card
          </Button>
        </Box>
      </DialogContent>
    </Dialog>
  );
};
