import { createTheme, alpha, Theme } from '@mui/material/styles';
import { ThemePlugin } from './themes/types';

export const createMuiThemeFromPlugin = (plugin: ThemePlugin): Theme => {
  const isDark = plugin.isDark;
  const c = plugin.colors;
  const glassFilter = 'none';
  const menuFilter = 'none';
  const menuSurface = c.bgMenu || c.bgSurface;

  return createTheme({
    palette: {
      mode: isDark ? 'dark' : 'light',
      primary: {
        main: c.accent,
        light: c.accentHover,
        dark: c.accent,
        contrastText: c.textInverse || '#ffffff',
      },
      secondary: {
        main: c.secondaryAccent,
        contrastText: c.textInverse || '#ffffff',
      },
      background: {
        default: c.bgCanvas,
        paper: c.bgSurface,
      },
      text: {
        primary: c.textPrimary,
        secondary: c.textSecondary,
      },
      divider: c.borderDefault,
    },
    shape: {
      borderRadius: 20,
    },
    zIndex: {
      mobileStepper: 1000,
      fab: 1050,
      speedDial: 1050,
      appBar: 1100,
      drawer: 1200,
      modal: 1600,
      snackbar: 1700,
      tooltip: 1800,
    },
    typography: {
      fontFamily: '"Nunito", "Google Sans", "Google Sans Text", system-ui, -apple-system, sans-serif',
      h5: {
        fontWeight: 800,
        letterSpacing: '-0.01em',
      },
      h6: {
        fontWeight: 700,
        letterSpacing: '-0.01em',
      },
      subtitle1: {
        fontWeight: 600,
      },
      body1: {
        fontSize: '0.96rem',
        lineHeight: 1.55,
      },
      body2: {
        fontSize: '0.88rem',
        lineHeight: 1.5,
      },
      caption: {
        fontSize: '0.78rem',
        fontWeight: 600,
        lineHeight: 1.4,
      },
      button: {
        fontWeight: 700,
        textTransform: 'none',
        letterSpacing: '0.01em',
      },
    },
    components: {
      MuiAppBar: {
        styleOverrides: {
          root: {
            backgroundColor: c.bgHeader || c.bgSurface,
            backdropFilter: glassFilter,
            WebkitBackdropFilter: glassFilter,
            boxShadow: 'none',
            borderBottom: `1px solid ${c.borderDefault}`,
            color: c.textPrimary,
          },
        },
      },
      MuiPaper: {
        styleOverrides: {
          root: {
            backgroundImage: 'none',
          },
        },
      },
      MuiPopover: {
        styleOverrides: {
          paper: {
            borderRadius: 18,
            backgroundColor: menuSurface,
            backgroundImage: 'none',
            backdropFilter: menuFilter,
            WebkitBackdropFilter: menuFilter,
            border: `1px solid ${c.borderDefault}`,
            color: c.textPrimary,
            boxShadow: isDark
              ? '0 18px 44px rgba(0, 0, 0, 0.72), inset 0 1px 0 rgba(255, 255, 255, 0.10)'
              : '0 14px 36px rgba(15, 23, 42, 0.14), inset 0 1px 0 rgba(255, 255, 255, 0.90)',
          },
        },
      },
      MuiMenu: {
        styleOverrides: {
          paper: {
            borderRadius: 18,
            backgroundColor: menuSurface,
            backgroundImage: 'none',
            backdropFilter: menuFilter,
            WebkitBackdropFilter: menuFilter,
            border: `1px solid ${c.borderDefault}`,
            color: c.textPrimary,
            boxShadow: isDark
              ? '0 18px 44px rgba(0, 0, 0, 0.72), inset 0 1px 0 rgba(255, 255, 255, 0.10)'
              : '0 14px 36px rgba(15, 23, 42, 0.14), inset 0 1px 0 rgba(255, 255, 255, 0.90)',
          },
        },
      },
      MuiMenuItem: {
        styleOverrides: {
          root: {
            borderRadius: 10,
            '&.Mui-selected': {
              backgroundColor: c.primaryContainer || c.accentSoft,
              color: c.onPrimaryContainer || c.accent,
            },
            '&.Mui-selected:hover': {
              backgroundColor: c.primaryContainer || c.accentSoft,
            },
          },
        },
      },
      MuiCard: {
        styleOverrides: {
          root: {
            borderRadius: 20,
            backgroundColor: c.bgSurface,
            backgroundImage: 'none',
            border: `1px solid ${c.borderDefault}`,
            boxShadow: isDark
              ? '0 6px 22px rgba(0, 0, 0, 0.42), inset 0 1px 0 rgba(255, 255, 255, 0.05)'
              : '0 4px 18px rgba(15, 23, 42, 0.06), inset 0 1px 0 rgba(255, 255, 255, 0.85)',
            transition: 'transform 0.15s ease, box-shadow 0.15s ease, border-color 0.15s ease',
            '&:hover': {
              borderColor: c.borderHover || c.accent,
              boxShadow: isDark
                ? '0 8px 26px rgba(0, 0, 0, 0.62)'
                : '0 6px 24px rgba(15, 23, 42, 0.09)',
            },
          },
        },
      },
      MuiButton: {
        styleOverrides: {
          root: {
            borderRadius: 16,
            padding: '9px 18px',
            minHeight: 38,
            fontSize: '0.88rem',
            boxShadow: 'none',
            fontFamily: '"Nunito", "Google Sans", sans-serif',
            '&:hover': {
              boxShadow: 'none',
            },
          },
          sizeSmall: {
            borderRadius: 13,
            padding: '6px 14px',
            minHeight: 33,
            fontSize: '0.8rem',
          },
          containedPrimary: {
            backgroundColor: c.accent,
            color: c.textInverse || '#ffffff',
            '&:hover': {
              backgroundColor: c.accentHover,
            },
          },
        },
      },
      MuiChip: {
        styleOverrides: {
          root: {
            borderRadius: 12,
            fontWeight: 700,
            fontSize: '0.8rem',
            fontFamily: '"Nunito", "Google Sans", sans-serif',
          },
          sizeSmall: {
            minHeight: 30,
            fontSize: '0.77rem',
            paddingLeft: 4,
            paddingRight: 4,
          },
          filled: {
            backgroundColor: c.bgSubtle || alpha(c.accent, 0.1),
            border: `1px solid ${c.borderSubtle || c.borderDefault}`,
            color: c.textSecondary,
          },
          filledPrimary: {
            backgroundColor: c.accent,
            color: c.textInverse || '#ffffff',
            border: `1px solid ${c.accent}`,
          },
        },
      },
      MuiBottomNavigation: {
        styleOverrides: {
          root: {
            backgroundColor: c.bgPill || c.bgHeader || c.bgSurface,
            backdropFilter: glassFilter,
            WebkitBackdropFilter: glassFilter,
            borderTop: `1px solid ${c.borderDefault}`,
            height: 64,
          },
        },
      },
      MuiBottomNavigationAction: {
        styleOverrides: {
          root: {
            color: c.textSecondary,
            padding: '6px 0',
            '&.Mui-selected': {
              color: c.accent,
            },
            '& .MuiBottomNavigationAction-label': {
              fontSize: '0.725rem',
              fontWeight: 600,
              fontFamily: '"Nunito", "Google Sans", sans-serif',
              marginTop: 3,
              '&.Mui-selected': {
                fontSize: '0.75rem',
                fontWeight: 800,
              },
            },
          },
        },
      },
      MuiDialog: {
        styleOverrides: {
          paper: {
            borderRadius: 24,
            backgroundColor: menuSurface,
            backgroundImage: 'none',
            backdropFilter: menuFilter,
            WebkitBackdropFilter: menuFilter,
            border: `1px solid ${c.borderDefault}`,
            color: c.textPrimary,
            boxShadow: isDark
              ? '0 24px 60px rgba(0, 0, 0, 0.78), inset 0 1px 0 rgba(255, 255, 255, 0.08)'
              : '0 20px 50px rgba(15, 23, 42, 0.16), inset 0 1px 0 rgba(255, 255, 255, 0.85)',
          },
        },
      },
    },
  });
};
