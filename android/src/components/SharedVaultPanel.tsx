import React, { useState, useMemo, useEffect } from 'react';
import {
  Box,
  Typography,
  Card,
  CardContent,
  Button,
  Chip,
  TextField,
  IconButton,
  CircularProgress,
  Alert,
  Collapse,
  useTheme,
  alpha,
} from '@mui/material';
import GroupIcon from '@mui/icons-material/Group';
import AddIcon from '@mui/icons-material/Add';
import PersonAddAlt1Icon from '@mui/icons-material/PersonAddAlt1';
import SyncIcon from '@mui/icons-material/Sync';
import ShareIcon from '@mui/icons-material/Share';
import ContentCopyIcon from '@mui/icons-material/ContentCopy';
import CheckIcon from '@mui/icons-material/Check';
import SearchIcon from '@mui/icons-material/Search';
import StarIcon from '@mui/icons-material/Star';
import BookmarkAddIcon from '@mui/icons-material/BookmarkAdd';
import DeleteOutlineIcon from '@mui/icons-material/DeleteOutline';
import ChatBubbleOutlineIcon from '@mui/icons-material/ChatBubbleOutline';
import AutoAwesomeIcon from '@mui/icons-material/AutoAwesome';
import LinkIcon from '@mui/icons-material/Link';
import CloudDownloadIcon from '@mui/icons-material/CloudDownload';
import CloseIcon from '@mui/icons-material/Close';
import VpnKeyIcon from '@mui/icons-material/VpnKey';
import { Repository } from '../types';
import { getStoredToken } from '../services/githubApi';
import { shareProject } from '../services/shareHelper';
import { triggerHaptic } from '../utils/haptics';
import { UI_RADIUS, UI_SPACING, UI_FONT, getUniformCardSx } from '../theme/uiTokens';
import {
  SharedVaultRoom,
  MergedSharedRepo,
  getSharedRooms,
  deleteSharedRoomLocal,
  mergeSharedRoomItems,
  formatSharedRoomCode,
  createSharedRoom,
  joinFriendSharedRoom,
  linkFriendCodeToRoom,
  pushMyRoomHalf,
  syncSharedRoom,
  addRepoToRoom,
  removeRepoFromRoom,
  updateRepoNoteInRoom,
  lookupRepoForSharedRoom,
  discoverMySharedRoomsFromGists,
} from '../services/sharedVault';

interface SharedVaultPanelProps {
  bookmarks: Repository[];
  starredList: Repository[];
  isBookmarked: (id: number) => boolean;
  onToggleBookmark: (repo: Repository) => void;
  onOpenDetail: (repo: Repository) => void;
  onOpenTokenDialog?: () => void;
  onRequestLoadStarred?: () => void;
  onShareMessage?: (msg: string) => void;
}

type RoomFilter = 'all' | 'both' | 'mine' | 'friend';

export const SharedVaultPanel: React.FC<SharedVaultPanelProps> = ({
  bookmarks,
  starredList,
  isBookmarked,
  onToggleBookmark,
  onOpenDetail,
  onOpenTokenDialog,
  onRequestLoadStarred,
  onShareMessage,
}) => {
  const theme = useTheme();
  const token = getStoredToken();

  const [rooms, setRooms] = useState<SharedVaultRoom[]>(getSharedRooms);
  const [activeRoomId, setActiveRoomId] = useState<string>(() => getSharedRooms()[0]?.id || '');
  const [setupMode, setSetupMode] = useState<'none' | 'create' | 'join'>('none');
  const [newRoomName, setNewRoomName] = useState<string>('Weekend Watchlist');
  const [joinCodeInput, setJoinCodeInput] = useState<string>('');
  const [linkFriendInput, setLinkFriendInput] = useState<string>('');
  const [editingFriendLink, setEditingFriendLink] = useState<boolean>(false);

  const [busyAction, setBusyAction] = useState<string>('');
  const [banner, setBanner] = useState<{ severity: 'success' | 'error'; text: string } | null>(null);
  const [copiedCode, setCopiedCode] = useState<boolean>(false);

  const [repoInput, setRepoInput] = useState<string>('');
  const [repoNoteInput, setRepoNoteInput] = useState<string>('');
  const [pickerOpen, setPickerOpen] = useState<boolean>(false);
  const [pickerSearch, setPickerSearch] = useState<string>('');

  const [filterMode, setFilterMode] = useState<RoomFilter>('all');
  const [searchText, setSearchText] = useState<string>('');
  const [editingNoteKey, setEditingNoteKey] = useState<string | null>(null);
  const [noteDraft, setNoteDraft] = useState<string>('');

  const activeRoom = useMemo(
    () => rooms.find((r) => r.id === activeRoomId) || rooms[0] || null,
    [rooms, activeRoomId]
  );

  useEffect(() => {
    if (!activeRoom && rooms.length > 0) {
      setActiveRoomId(rooms[0].id);
    }
  }, [activeRoom, rooms]);

  const mergedItems = useMemo(
    () => (activeRoom ? mergeSharedRoomItems(activeRoom) : []),
    [activeRoom]
  );

  const counts = useMemo(() => {
    let both = 0;
    let mine = 0;
    let friend = 0;
    for (const item of mergedItems) {
      if (item.status === 'both') both++;
      if (item.inMine) mine++;
      if (item.inFriend) friend++;
    }
    return { all: mergedItems.length, both, mine, friend };
  }, [mergedItems]);

  const filteredItems = useMemo(() => {
    const q = searchText.trim().toLowerCase();
    return mergedItems.filter((item) => {
      if (filterMode === 'both' && item.status !== 'both') return false;
      if (filterMode === 'mine' && !item.inMine) return false;
      if (filterMode === 'friend' && !item.inFriend) return false;
      if (!q) return true;
      return (
        item.repo.full_name.toLowerCase().includes(q) ||
        (item.repo.description || '').toLowerCase().includes(q) ||
        (item.myItem?.note || '').toLowerCase().includes(q) ||
        (item.friendItem?.note || '').toLowerCase().includes(q)
      );
    });
  }, [mergedItems, filterMode, searchText]);

  const pickerPool = useMemo(() => {
    const map = new Map<string, Repository>();
    for (const r of [...bookmarks, ...starredList]) {
      const k = r.full_name.toLowerCase();
      if (!map.has(k)) map.set(k, r);
    }
    const q = pickerSearch.trim().toLowerCase();
    return Array.from(map.values()).filter(
      (r) =>
        !q ||
        r.full_name.toLowerCase().includes(q) ||
        (r.description || '').toLowerCase().includes(q)
    );
  }, [bookmarks, starredList, pickerSearch]);

  const cardSurface = getUniformCardSx(theme);

  const refreshFromStore = (focusId?: string) => {
    const next = getSharedRooms();
    setRooms(next);
    if (focusId) setActiveRoomId(focusId);
  };

  const handleCopyCode = (gistId: string) => {
    triggerHaptic(10);
    const code = formatSharedRoomCode(gistId);
    navigator.clipboard.writeText(code).catch(() => {});
    setCopiedCode(true);
    setBanner({ severity: 'success', text: 'Copied Room Code! Send it to your friend to pair watchlists.' });
    onShareMessage?.('Copied Shared Room Code');
    setTimeout(() => setCopiedCode(false), 1800);
  };

  const handleShareInvite = async (room: SharedVaultRoom) => {
    if (!room.myGistId) return;
    triggerHaptic(10);
    const code = formatSharedRoomCode(room.myGistId);
    const status = await shareProject(
      `Join "${room.roomName}" on OneGitVault`,
      `Let's watch GitHub repos together in OneGitVault! Open Vault -> Friends and paste my Room Code:\n${code}`,
      `https://gist.github.com/${room.myGistId}`
    );
    if (status === 'copied') {
      onShareMessage?.('Invite link copied to clipboard');
    }
  };

  const handleCreateRoom = async () => {
    triggerHaptic(10);
    setBusyAction('create');
    setBanner(null);
    const res = await createSharedRoom(newRoomName, token);
    refreshFromStore(res.room.id);
    setBanner({ severity: res.ok ? 'success' : 'error', text: res.message });
    if (res.ok) {
      setSetupMode('none');
      setNewRoomName('Weekend Watchlist');
    }
    setBusyAction('');
  };

  const handleJoinRoom = async () => {
    triggerHaptic(10);
    setBusyAction('join');
    setBanner(null);
    const res = await joinFriendSharedRoom(joinCodeInput, '', token);
    if (res.room.id !== 'invalid' && res.room.id !== 'failed') {
      refreshFromStore(res.room.id);
      setSetupMode('none');
      setJoinCodeInput('');
    }
    setBanner({
      severity: res.ok ? 'success' : 'error',
      text: res.warning ? `${res.message} ${res.warning}` : res.message,
    });
    setBusyAction('');
  };

  const handleLinkFriend = async () => {
    if (!activeRoom) return;
    triggerHaptic(10);
    setBusyAction('link');
    setBanner(null);
    const res = await linkFriendCodeToRoom(activeRoom, linkFriendInput, token);
    refreshFromStore(res.room.id);
    setBanner({ severity: res.ok ? 'success' : 'error', text: res.message });
    if (res.ok) {
      setLinkFriendInput('');
      setEditingFriendLink(false);
    }
    setBusyAction('');
  };

  const handleSyncBoth = async () => {
    if (!activeRoom) return;
    triggerHaptic(10);
    setBusyAction('sync');
    setBanner(null);
    const res = await syncSharedRoom(activeRoom, token);
    refreshFromStore(res.room.id);
    setBanner({ severity: res.ok ? 'success' : 'error', text: res.message });
    setBusyAction('');
  };

  const handlePublishReplyHalf = async () => {
    if (!activeRoom) return;
    triggerHaptic(10);
    setBusyAction('publish');
    const res = await pushMyRoomHalf(activeRoom, token);
    refreshFromStore(res.room.id);
    setBanner({ severity: res.ok ? 'success' : 'error', text: res.message });
    setBusyAction('');
  };

  const handleRestoreRooms = async () => {
    triggerHaptic(8);
    setBusyAction('discover');
    setBanner(null);
    const res = await discoverMySharedRoomsFromGists(token);
    refreshFromStore(res.rooms[0]?.id);
    setBanner({
      severity: res.error ? 'error' : 'success',
      text:
        res.error ||
        (res.addedCount > 0
          ? `Restored ${res.addedCount} Shared Room(s) from your GitHub Gists!`
          : 'All your Shared Rooms are already up to date.'),
    });
    setBusyAction('');
  };

  const handleAddBySlug = async () => {
    if (!activeRoom) return;
    triggerHaptic(10);
    setBusyAction('add');
    setBanner(null);
    const lookup = await lookupRepoForSharedRoom(repoInput);
    if (!lookup.ok || !lookup.repo) {
      setBanner({ severity: 'error', text: lookup.error || 'Repository not found.' });
      setBusyAction('');
      return;
    }
    const res = await addRepoToRoom(activeRoom, lookup.repo, repoNoteInput, token);
    refreshFromStore(res.room.id);
    setBanner({ severity: res.ok ? 'success' : 'error', text: res.message });
    if (res.ok) {
      setRepoInput('');
      setRepoNoteInput('');
    }
    setBusyAction('');
  };

  const handleQuickAddRepo = async (repo: Repository, note: string = '') => {
    if (!activeRoom) return;
    triggerHaptic(8);
    setBusyAction(`add:${repo.full_name}`);
    const res = await addRepoToRoom(activeRoom, repo, note, token);
    refreshFromStore(res.room.id);
    setBanner({ severity: res.ok ? 'success' : 'error', text: res.message });
    setBusyAction('');
  };

  const handleRemoveMine = async (item: MergedSharedRepo) => {
    if (!activeRoom) return;
    triggerHaptic(8);
    setBusyAction(`rm:${item.key}`);
    const res = await removeRepoFromRoom(activeRoom, item.repo.full_name, token);
    refreshFromStore(res.room.id);
    setBanner({ severity: res.ok ? 'success' : 'error', text: res.message });
    setBusyAction('');
  };

  const handleSaveNote = async (fullName: string) => {
    if (!activeRoom) return;
    triggerHaptic(8);
    setBusyAction(`note:${fullName}`);
    const res = await updateRepoNoteInRoom(activeRoom, fullName, noteDraft, token);
    refreshFromStore(res.room.id);
    setBanner({ severity: res.ok ? 'success' : 'error', text: res.message });
    setEditingNoteKey(null);
    setNoteDraft('');
    setBusyAction('');
  };

  const handleDeleteLocalRoom = (roomId: string) => {
    triggerHaptic(10);
    const next = deleteSharedRoomLocal(roomId);
    setRooms(next);
    setActiveRoomId(next[0]?.id || '');
    setBanner({ severity: 'success', text: 'Removed room locally (GitHub Gist stays safe).' });
  };

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: UI_SPACING.sectionGap, pt: 0.5 }}>
      {/* ── Top Room Header & Controls ── */}
      <Card sx={cardSurface}>
        <CardContent sx={{ p: UI_SPACING.cardPad, display: 'flex', flexDirection: 'column', gap: 1.35 }}>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
            <GroupIcon color="primary" sx={{ fontSize: 24 }} />
            <Box>
              <Typography sx={{ fontWeight: 800, fontSize: UI_FONT.pageTitle }}>
                Friends Shared Watch Rooms
              </Typography>
              <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: UI_FONT.meta, display: 'block', lineHeight: 1.4 }}>
                Watch GitHub repos together with private paired Gist codes — zero server required.
              </Typography>
            </Box>
          </Box>

          <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.9 }}>
            <Button
              size="small"
              variant="contained"
              startIcon={<AddIcon fontSize="small" />}
              onClick={() => setSetupMode((m) => (m === 'create' ? 'none' : 'create'))}
              sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 800, fontSize: '0.8rem' }}
            >
              New Room
            </Button>
            <Button
              size="small"
              variant="outlined"
              startIcon={<PersonAddAlt1Icon fontSize="small" />}
              onClick={() => setSetupMode((m) => (m === 'join' ? 'none' : 'join'))}
              sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 700, fontSize: '0.8rem' }}
            >
              Join Code
            </Button>
            {token ? (
              <Button
                size="small"
                variant="outlined"
                startIcon={busyAction === 'discover' ? <CircularProgress size={14} /> : <CloudDownloadIcon fontSize="small" />}
                disabled={Boolean(busyAction)}
                onClick={handleRestoreRooms}
                sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 700, fontSize: '0.8rem' }}
              >
                Restore
              </Button>
            ) : (
              onOpenTokenDialog && (
                <Button
                  size="small"
                  variant="outlined"
                  startIcon={<VpnKeyIcon fontSize="small" />}
                  onClick={onOpenTokenDialog}
                  sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 700, fontSize: '0.8rem' }}
                >
                  Sign In to Reply
                </Button>
              )
            )}
          </Box>

          <Collapse in={setupMode === 'create'}>
            <Box sx={{ display: 'flex', gap: 0.75, pt: 0.5 }}>
              <TextField
                fullWidth
                size="small"
                label="Room Name"
                value={newRoomName}
                onChange={(e) => setNewRoomName(e.target.value)}
                inputProps={{ style: { fontSize: '0.78rem' } }}
              />
              <Button
                variant="contained"
                size="small"
                disabled={busyAction === 'create'}
                onClick={handleCreateRoom}
                sx={{ borderRadius: '10px', textTransform: 'none', fontWeight: 800, flexShrink: 0 }}
              >
                Create
              </Button>
            </Box>
          </Collapse>

          <Collapse in={setupMode === 'join'}>
            <Box sx={{ display: 'flex', gap: 0.75, pt: 0.5 }}>
              <TextField
                fullWidth
                size="small"
                label="Friend's Room Code or Gist URL"
                placeholder="ogv-room:v1:..."
                value={joinCodeInput}
                onChange={(e) => setJoinCodeInput(e.target.value)}
                inputProps={{ style: { fontFamily: 'monospace', fontSize: '0.74rem' } }}
              />
              <Button
                variant="contained"
                size="small"
                disabled={busyAction === 'join' || !joinCodeInput.trim()}
                onClick={handleJoinRoom}
                sx={{ borderRadius: '10px', textTransform: 'none', fontWeight: 800, flexShrink: 0 }}
              >
                Join
              </Button>
            </Box>
          </Collapse>

          {rooms.length > 0 && (
            <Box sx={{ display: 'flex', gap: 0.65, overflowX: 'auto', pb: 0.25, scrollbarWidth: 'none', '&::-webkit-scrollbar': { display: 'none' } }}>
              {rooms.map((rm) => {
                const active = activeRoom?.id === rm.id;
                const count = mergeSharedRoomItems(rm).length;
                return (
                  <Chip
                    key={rm.id}
                    label={`${rm.roomName} (${count})`}
                    size="small"
                    color={active ? 'primary' : 'default'}
                    variant={active ? 'filled' : 'outlined'}
                    onClick={() => {
                      triggerHaptic(6);
                      setActiveRoomId(rm.id);
                    }}
                    onDelete={active ? () => handleDeleteLocalRoom(rm.id) : undefined}
                    sx={{ fontWeight: 700, fontSize: '0.72rem', flexShrink: 0 }}
                  />
                );
              })}
            </Box>
          )}

          {banner && (
            <Alert severity={banner.severity} onClose={() => setBanner(null)} sx={{ py: 0.25, fontSize: '0.74rem', borderRadius: '12px' }}>
              {banner.text}
            </Alert>
          )}
        </CardContent>
      </Card>

      {/* ── Walkthrough Empty State ── */}
      {!activeRoom ? (
        <Card sx={cardSurface}>
          <CardContent sx={{ p: '16px !important', display: 'flex', flexDirection: 'column', gap: 1.25 }}>
            <Typography sx={{ fontWeight: 800, fontSize: '0.88rem' }}>
              How Watching Together Works
            </Typography>
            <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: '0.74rem', lineHeight: 1.45 }}>
              1. Tap <strong>New Room</strong> to create an unlisted Secret Gist room code and share it with your friend via WhatsApp or Telegram.
            </Typography>
            <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: '0.74rem', lineHeight: 1.45 }}>
              2. Your friend pastes your code with <strong>Join Code</strong>, gets their own reply code, and both watchlists merge seamlessly!
            </Typography>
          </CardContent>
        </Card>
      ) : (
        <>
          {/* ── Active Room Pairing & Add Bar ── */}
          <Card sx={cardSurface}>
            <CardContent sx={{ p: UI_SPACING.cardPad, display: 'flex', flexDirection: 'column', gap: 1.35 }}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
                <Box sx={{ minWidth: 0 }}>
                  <Typography noWrap sx={{ fontWeight: 800, fontSize: UI_FONT.cardTitle }}>
                    {activeRoom.roomName}
                  </Typography>
                  <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: UI_FONT.meta, display: 'block' }}>
                    You ({activeRoom.myItems.length}) · @{activeRoom.friendLabel} ({activeRoom.friendItems.length})
                  </Typography>
                </Box>
                <Button
                  size="small"
                  variant="contained"
                  startIcon={<SyncIcon fontSize="small" />}
                  disabled={busyAction === 'sync'}
                  onClick={handleSyncBoth}
                  sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontWeight: 800, fontSize: '0.8rem', flexShrink: 0 }}
                >
                  Sync Both
                </Button>
              </Box>

              {/* My Invite Code Controls */}
              <Box sx={{ p: 1.4, borderRadius: UI_RADIUS.panel, bgcolor: alpha(theme.palette.primary.main, 0.06), display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
                <Box sx={{ minWidth: 0 }}>
                  <Typography sx={{ fontSize: UI_FONT.badge, fontWeight: 800, color: 'primary.main', textTransform: 'uppercase', fontFamily: 'monospace' }}>
                    Your Room Code
                  </Typography>
                  <Typography noWrap sx={{ fontFamily: 'monospace', fontSize: UI_FONT.meta, mt: 0.25 }}>
                    {activeRoom.myGistId ? formatSharedRoomCode(activeRoom.myGistId) : 'Read-only (Publish to add repos)'}
                  </Typography>
                </Box>
                {activeRoom.myGistId ? (
                  <Box sx={{ display: 'flex', gap: 0.6, flexShrink: 0 }}>
                    <IconButton size="small" onClick={() => handleCopyCode(activeRoom.myGistId!)}>
                      {copiedCode ? <CheckIcon color="success" fontSize="small" /> : <ContentCopyIcon fontSize="small" />}
                    </IconButton>
                    <IconButton size="small" color="primary" onClick={() => handleShareInvite(activeRoom)}>
                      <ShareIcon fontSize="small" />
                    </IconButton>
                  </Box>
                ) : (
                  <Button
                    size="small"
                    variant="contained"
                    disabled={busyAction === 'publish'}
                    onClick={handlePublishReplyHalf}
                    sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontSize: '0.78rem', fontWeight: 800, flexShrink: 0 }}
                  >
                    Publish
                  </Button>
                )}
              </Box>

              {/* Friend Code Linking */}
              {activeRoom.friendGistId && !editingFriendLink ? (
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', px: 1.4, py: 0.9, borderRadius: UI_RADIUS.panel, bgcolor: alpha(theme.palette.text.primary, 0.04) }}>
                  <Typography noWrap sx={{ fontSize: UI_FONT.meta, fontFamily: 'monospace', color: 'text.secondary' }}>
                    Paired: @{activeRoom.friendLabel} ({formatSharedRoomCode(activeRoom.friendGistId)})
                  </Typography>
                  <Button
                    size="small"
                    onClick={() => {
                      setLinkFriendInput(formatSharedRoomCode(activeRoom.friendGistId!));
                      setEditingFriendLink(true);
                    }}
                    sx={{ textTransform: 'none', fontSize: UI_FONT.meta, minWidth: 0 }}
                  >
                    Edit
                  </Button>
                </Box>
              ) : (
                <Box sx={{ display: 'flex', gap: 0.65, alignItems: 'center' }}>
                  <TextField
                    fullWidth
                    size="small"
                    placeholder="Paste friend's reply code (ogv-room:v1:...)"
                    value={linkFriendInput}
                    onChange={(e) => setLinkFriendInput(e.target.value)}
                    inputProps={{ style: { fontFamily: 'monospace', fontSize: '0.72rem' } }}
                  />
                  <Button
                    size="small"
                    variant="contained"
                    startIcon={<LinkIcon fontSize="small" />}
                    disabled={busyAction === 'link' || !linkFriendInput.trim()}
                    onClick={handleLinkFriend}
                    sx={{ borderRadius: '10px', textTransform: 'none', fontWeight: 700, flexShrink: 0 }}
                  >
                    Pair
                  </Button>
                  {editingFriendLink && (
                    <IconButton size="small" onClick={() => setEditingFriendLink(false)}>
                      <CloseIcon fontSize="small" />
                    </IconButton>
                  )}
                </Box>
              )}

              {/* Add Repo Form */}
              <Box sx={{ display: 'flex', flexDirection: 'column', gap: 0.75, pt: 0.5, borderTop: `1px solid ${alpha(theme.palette.divider, 0.7)}` }}>
                <TextField
                  fullWidth
                  size="small"
                  placeholder="Add repo (e.g. ollama/ollama or github.com/...)"
                  value={repoInput}
                  onChange={(e) => setRepoInput(e.target.value)}
                  inputProps={{ style: { fontFamily: 'monospace', fontSize: '0.74rem' } }}
                />
                <TextField
                  fullWidth
                  size="small"
                  placeholder="Optional note for your friend..."
                  value={repoNoteInput}
                  onChange={(e) => setRepoNoteInput(e.target.value)}
                  inputProps={{ style: { fontSize: '0.74rem' } }}
                />
                <Box sx={{ display: 'flex', gap: 0.75 }}>
                  <Button
                    fullWidth
                    size="small"
                    variant="contained"
                    startIcon={<AddIcon fontSize="small" />}
                    disabled={busyAction === 'add' || !repoInput.trim()}
                    onClick={handleAddBySlug}
                    sx={{ borderRadius: '10px', textTransform: 'none', fontWeight: 800, fontSize: '0.72rem' }}
                  >
                    Watch Together
                  </Button>
                  <Button
                    fullWidth
                    size="small"
                    variant="outlined"
                    startIcon={<BookmarkAddIcon fontSize="small" />}
                    onClick={() => {
                      const next = !pickerOpen;
                      setPickerOpen(next);
                      if (next) onRequestLoadStarred?.();
                    }}
                    sx={{ borderRadius: '10px', textTransform: 'none', fontWeight: 700, fontSize: '0.72rem' }}
                  >
                    {pickerOpen ? 'Hide Picker' : 'From Vault'}
                  </Button>
                </Box>
              </Box>

              {/* Inline Vault Picker */}
              <Collapse in={pickerOpen}>
                <Box sx={{ pt: 0.5, display: 'flex', flexDirection: 'column', gap: 0.75 }}>
                  <TextField
                    fullWidth
                    size="small"
                    placeholder="Filter your Vault & Starred..."
                    value={pickerSearch}
                    onChange={(e) => setPickerSearch(e.target.value)}
                    inputProps={{ style: { fontSize: '0.72rem' } }}
                  />
                  <Box sx={{ maxHeight: 190, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 0.6 }}>
                    {pickerPool.slice(0, 25).map((r) => {
                      const added = activeRoom.myItems.some(
                        (i) => i.repo.full_name.toLowerCase() === r.full_name.toLowerCase()
                      );
                      return (
                        <Box
                          key={r.full_name}
                          sx={{
                            p: 0.9,
                            borderRadius: '10px',
                            bgcolor: alpha(theme.palette.text.primary, 0.03),
                            display: 'flex',
                            justifyContent: 'space-between',
                            alignItems: 'center',
                            gap: 1,
                          }}
                        >
                          <Typography noWrap sx={{ fontFamily: 'monospace', fontSize: '0.72rem', fontWeight: 700 }}>
                            {r.full_name}
                          </Typography>
                          <Button
                            size="small"
                            variant={added ? 'text' : 'contained'}
                            disabled={added}
                            onClick={() => handleQuickAddRepo(r)}
                            sx={{ borderRadius: '8px', textTransform: 'none', fontSize: '0.68rem', minWidth: 0, px: 1.2 }}
                          >
                            {added ? 'Added' : '+ Add'}
                          </Button>
                        </Box>
                      );
                    })}
                    {pickerPool.length === 0 && (
                      <Typography variant="caption" sx={{ color: 'text.secondary', py: 1 }}>
                        Bookmark or star a repository first, or type owner/repo above.
                      </Typography>
                    )}
                  </Box>
                </Box>
              </Collapse>
            </CardContent>
          </Card>

          {/* ── Filter Chips + Search ── */}
          <Box sx={{ display: 'flex', flexDirection: 'column', gap: 0.75 }}>
            <Box sx={{ display: 'flex', gap: 0.6, overflowX: 'auto', pb: 0.25, scrollbarWidth: 'none', '&::-webkit-scrollbar': { display: 'none' } }}>
              {([
                { id: 'all', label: `All (${counts.all})` },
                { id: 'both', label: `Together (${counts.both})` },
                { id: 'mine', label: `Yours (${counts.mine})` },
                { id: 'friend', label: `@${activeRoom.friendLabel} (${counts.friend})` },
              ] as const).map((tab) => (
                <Chip
                  key={tab.id}
                  size="small"
                  label={tab.label}
                  color={filterMode === tab.id ? 'primary' : 'default'}
                  variant={filterMode === tab.id ? 'filled' : 'outlined'}
                  onClick={() => setFilterMode(tab.id)}
                  sx={{ fontWeight: 700, fontSize: '0.7rem', flexShrink: 0 }}
                />
              ))}
            </Box>

            <TextField
              fullWidth
              size="small"
              placeholder="Search shared repos & notes..."
              value={searchText}
              onChange={(e) => setSearchText(e.target.value)}
              InputProps={{
                startAdornment: <SearchIcon sx={{ fontSize: 16, color: 'text.secondary', mr: 0.75 }} />,
                style: { fontSize: '0.76rem' },
              }}
            />
          </Box>

          {/* ── Merged Repositories List ── */}
          {filteredItems.length === 0 ? (
            <Box sx={{ textAlign: 'center', py: 6, px: 2, borderRadius: '18px', border: `1px dashed ${theme.palette.divider}` }}>
              <GroupIcon sx={{ fontSize: 38, color: 'text.disabled', mb: 1 }} />
              <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                {counts.all === 0 ? 'Shared Room is Empty' : 'No Matching Shared Repos'}
              </Typography>
              <Typography variant="caption" sx={{ color: 'text.secondary', display: 'block', mt: 0.4 }}>
                Add an owner/repo above or sync with your friend to start watching together!
              </Typography>
            </Box>
          ) : (
            filteredItems.map((item) => {
              const isEditing = editingNoteKey === item.key;
              const savedPersonal = isBookmarked(item.repo.id);
              return (
                <Card key={item.key} sx={cardSurface}>
                  <CardContent sx={{ p: UI_SPACING.cardPad, display: 'flex', flexDirection: 'column', gap: 1.15 }}>
                    <Box
                      onClick={() => {
                        triggerHaptic(8);
                        onOpenDetail(item.repo);
                      }}
                      sx={{ cursor: 'pointer', display: 'flex', flexDirection: 'column', gap: 0.6 }}
                    >
                      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
                        <Typography noWrap sx={{ fontWeight: 800, fontSize: '0.94rem', fontFamily: 'monospace' }}>
                          {item.repo.full_name}
                        </Typography>
                        <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.4, color: '#fbbf24', flexShrink: 0 }}>
                          <StarIcon sx={{ fontSize: 16 }} />
                          <Typography sx={{ fontSize: UI_FONT.meta, fontWeight: 800, fontFamily: 'monospace', color: 'text.primary' }}>
                            {item.repo.stargazers_count >= 1000
                              ? `${(item.repo.stargazers_count / 1000).toFixed(1)}k`
                              : item.repo.stargazers_count}
                          </Typography>
                        </Box>
                      </Box>

                      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.6, alignItems: 'center' }}>
                        {item.status === 'both' ? (
                          <Chip
                            size="small"
                            icon={<AutoAwesomeIcon sx={{ fontSize: '14px !important' }} />}
                            label="Watching Together"
                            color="success"
                            sx={{ height: 26, minHeight: '26px !important', fontSize: UI_FONT.badge, fontWeight: 800 }}
                          />
                        ) : item.status === 'mine' ? (
                          <Chip
                            size="small"
                            label="Added by You"
                            color="primary"
                            variant="outlined"
                            sx={{ height: 26, minHeight: '26px !important', fontSize: UI_FONT.badge, fontWeight: 700 }}
                          />
                        ) : (
                          <Chip
                            size="small"
                            label={`From @${activeRoom.friendLabel}`}
                            color="warning"
                            variant="outlined"
                            sx={{ height: 26, minHeight: '26px !important', fontSize: UI_FONT.badge, fontWeight: 700 }}
                          />
                        )}
                      </Box>

                      <Typography variant="caption" sx={{ color: 'text.secondary', fontSize: UI_FONT.compactBody, lineHeight: 1.45 }}>
                        {item.repo.description || 'No description provided.'}
                      </Typography>
                    </Box>

                    {/* Notes Display */}
                    {(item.friendItem?.note || item.myItem?.note) && !isEditing && (
                      <Box sx={{ display: 'flex', flexDirection: 'column', gap: 0.6 }}>
                        {item.friendItem?.note && (
                          <Box sx={{ p: 1.15, borderRadius: UI_RADIUS.chip, bgcolor: alpha(theme.palette.text.primary, 0.04) }}>
                            <Typography variant="caption" sx={{ fontSize: UI_FONT.meta }}>
                              <strong>@{activeRoom.friendLabel}:</strong> {item.friendItem.note}
                            </Typography>
                          </Box>
                        )}
                        {item.myItem?.note && (
                          <Box sx={{ p: 1.15, borderRadius: UI_RADIUS.chip, bgcolor: alpha(theme.palette.primary.main, 0.08) }}>
                            <Typography variant="caption" sx={{ fontSize: UI_FONT.meta }}>
                              <strong>You:</strong> {item.myItem.note}
                            </Typography>
                          </Box>
                        )}
                      </Box>
                    )}

                    {/* Inline Note Edit */}
                    {isEditing && (
                      <Box sx={{ display: 'flex', gap: 0.75 }}>
                        <TextField
                          fullWidth
                          size="small"
                          value={noteDraft}
                          onChange={(e) => setNoteDraft(e.target.value)}
                          placeholder="Leave a note for your friend..."
                          inputProps={{ style: { fontSize: '0.84rem' } }}
                        />
                        <Button
                          size="small"
                          variant="contained"
                          onClick={() => handleSaveNote(item.repo.full_name)}
                          sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontSize: '0.78rem', minWidth: 0, px: 1.5 }}
                        >
                          Save
                        </Button>
                        <IconButton size="small" onClick={() => setEditingNoteKey(null)}>
                          <CloseIcon fontSize="small" />
                        </IconButton>
                      </Box>
                    )}

                    {/* Action Row */}
                    <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 0.75, pt: 0.4 }}>
                      <Box sx={{ display: 'flex', gap: 0.75, flexWrap: 'wrap' }}>
                        {!item.inMine && (
                          <Button
                            size="small"
                            variant="contained"
                            startIcon={<AddIcon fontSize="small" />}
                            onClick={() => handleQuickAddRepo(item.repo)}
                            sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontSize: '0.78rem', fontWeight: 800, py: 0.45 }}
                          >
                            Watch Too
                          </Button>
                        )}
                        {!savedPersonal && (
                          <Button
                            size="small"
                            variant="outlined"
                            startIcon={<BookmarkAddIcon fontSize="small" />}
                            onClick={() => onToggleBookmark(item.repo)}
                            sx={{ borderRadius: UI_RADIUS.chip, textTransform: 'none', fontSize: '0.78rem', fontWeight: 700, py: 0.45 }}
                          >
                            Save
                          </Button>
                        )}
                        {item.inMine && !isEditing && (
                          <Button
                            size="small"
                            variant="outlined"
                            startIcon={<ChatBubbleOutlineIcon fontSize="small" />}
                            onClick={() => {
                              setEditingNoteKey(item.key);
                              setNoteDraft(item.myItem?.note || '');
                            }}
                            sx={{ borderRadius: '10px', textTransform: 'none', fontSize: '0.68rem', fontWeight: 700, py: 0.35 }}
                          >
                            {item.myItem?.note ? 'Edit Note' : 'Note'}
                          </Button>
                        )}
                      </Box>

                      {item.inMine && (
                        <IconButton
                          size="small"
                          color="error"
                          onClick={() => handleRemoveMine(item)}
                          title="Remove from your Shared Room list"
                        >
                          <DeleteOutlineIcon fontSize="small" />
                        </IconButton>
                      )}
                    </Box>
                  </CardContent>
                </Card>
              );
            })
          )}
        </>
      )}
    </Box>
  );
};
