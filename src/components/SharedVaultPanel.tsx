import React, { useState, useMemo, useEffect } from 'react';
import {
  Users,
  Plus,
  UserPlus,
  RefreshCw,
  Copy,
  Check,
  Search,
  Star,
  BookOpen,
  Trash2,
  MessageSquare,
  Sparkles,
  BookmarkPlus,
  Link2,
  Loader2,
  AlertCircle,
  DownloadCloud,
  X,
  Key,
} from 'lucide-react';
import { Repository } from '../types';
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
import { storageService } from '../services/storage';

interface SharedVaultPanelProps {
  bookmarks: Repository[];
  starredList: Repository[];
  onSaveToVault: (repo: Repository) => void;
  isInVault: (repo: Repository) => boolean;
  onSelectRepo: (repo: Repository) => void;
  onOpenTokenModal?: () => void;
  onRequestLoadStarred?: () => void;
}

type RoomFilter = 'all' | 'both' | 'mine' | 'friend';

export const SharedVaultPanel: React.FC<SharedVaultPanelProps> = ({
  bookmarks,
  starredList,
  onSaveToVault,
  isInVault,
  onSelectRepo,
  onOpenTokenModal,
  onRequestLoadStarred,
}) => {
  const token = storageService.getGithubToken();
  const [rooms, setRooms] = useState<SharedVaultRoom[]>(getSharedRooms);
  const [activeRoomId, setActiveRoomId] = useState<string>(() => getSharedRooms()[0]?.id || '');

  // Setup & Join states
  const [setupMode, setSetupMode] = useState<'none' | 'create' | 'join'>('none');
  const [newRoomName, setNewRoomName] = useState<string>('Weekend Watchlist');
  const [joinCodeInput, setJoinCodeInput] = useState<string>('');
  const [linkFriendInput, setLinkFriendInput] = useState<string>('');
  const [editingFriendLink, setEditingFriendLink] = useState<boolean>(false);

  // Sync & Add Repo state
  const [busyAction, setBusyAction] = useState<string>('');
  const [statusBanner, setStatusBanner] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);
  const [copiedCode, setCopiedCode] = useState<boolean>(false);

  const [repoInput, setRepoInput] = useState<string>('');
  const [repoNoteInput, setRepoNoteInput] = useState<string>('');
  const [showVaultPicker, setShowVaultPicker] = useState<boolean>(false);
  const [pickerSearch, setPickerSearch] = useState<string>('');

  // Filters & Inline note editor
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

  const vaultPickerRepos = useMemo(() => {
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

  const refreshRoomsFromStore = (focusRoomId?: string) => {
    const next = getSharedRooms();
    setRooms(next);
    if (focusRoomId) setActiveRoomId(focusRoomId);
  };

  const handleCopyCode = (gistId: string) => {
    const code = formatSharedRoomCode(gistId);
    navigator.clipboard.writeText(code).catch(() => {});
    setCopiedCode(true);
    setStatusBanner({
      type: 'ok',
      text: 'Copied Room Code! Send it to your friend so they can paste it into Vault -> Shared Watch.',
    });
    setTimeout(() => setCopiedCode(false), 2000);
  };

  const handleCreateRoom = async () => {
    setBusyAction('create');
    setStatusBanner(null);
    const res = await createSharedRoom(newRoomName, token);
    refreshRoomsFromStore(res.room.id);
    setStatusBanner({ type: res.ok ? 'ok' : 'err', text: res.message });
    if (res.ok) {
      setSetupMode('none');
      setNewRoomName('Weekend Watchlist');
    }
    setBusyAction('');
  };

  const handleJoinRoom = async () => {
    setBusyAction('join');
    setStatusBanner(null);
    const res = await joinFriendSharedRoom(joinCodeInput, '', token);
    if (res.room.id !== 'invalid' && res.room.id !== 'failed') {
      refreshRoomsFromStore(res.room.id);
      setSetupMode('none');
      setJoinCodeInput('');
    }
    setStatusBanner({
      type: res.ok ? 'ok' : 'err',
      text: res.warning ? `${res.message} ${res.warning}` : res.message,
    });
    setBusyAction('');
  };

  const handleLinkFriend = async () => {
    if (!activeRoom) return;
    setBusyAction('link');
    setStatusBanner(null);
    const res = await linkFriendCodeToRoom(activeRoom, linkFriendInput, token);
    refreshRoomsFromStore(res.room.id);
    setStatusBanner({ type: res.ok ? 'ok' : 'err', text: res.message });
    if (res.ok) {
      setLinkFriendInput('');
      setEditingFriendLink(false);
    }
    setBusyAction('');
  };

  const handleSyncRoom = async () => {
    if (!activeRoom) return;
    setBusyAction('sync');
    setStatusBanner(null);
    const res = await syncSharedRoom(activeRoom, token);
    refreshRoomsFromStore(res.room.id);
    setStatusBanner({ type: res.ok ? 'ok' : 'err', text: res.message });
    setBusyAction('');
  };

  const handleGenerateMyHalf = async () => {
    if (!activeRoom) return;
    setBusyAction('publish');
    setStatusBanner(null);
    const res = await pushMyRoomHalf(activeRoom, token);
    refreshRoomsFromStore(res.room.id);
    setStatusBanner({ type: res.ok ? 'ok' : 'err', text: res.message });
    setBusyAction('');
  };

  const handleRestoreFromGithub = async () => {
    setBusyAction('discover');
    setStatusBanner(null);
    const res = await discoverMySharedRoomsFromGists(token);
    refreshRoomsFromStore(res.rooms[0]?.id);
    setStatusBanner({
      type: res.error ? 'err' : 'ok',
      text:
        res.error ||
        (res.addedCount > 0
          ? `Restored ${res.addedCount} Shared Room(s) from your GitHub Gists!`
          : 'All your GitHub Shared Rooms are already synced locally.'),
    });
    setBusyAction('');
  };

  const handleAddBySlug = async () => {
    if (!activeRoom) return;
    setBusyAction('add');
    setStatusBanner(null);
    const lookup = await lookupRepoForSharedRoom(repoInput);
    if (!lookup.ok || !lookup.repo) {
      setStatusBanner({ type: 'err', text: lookup.error || 'Repository lookup failed.' });
      setBusyAction('');
      return;
    }
    const res = await addRepoToRoom(activeRoom, lookup.repo, repoNoteInput, token);
    refreshRoomsFromStore(res.room.id);
    setStatusBanner({ type: res.ok ? 'ok' : 'err', text: res.message });
    if (res.ok) {
      setRepoInput('');
      setRepoNoteInput('');
    }
    setBusyAction('');
  };

  const handleQuickAddRepo = async (repo: Repository, note: string = '') => {
    if (!activeRoom) return;
    setBusyAction(`add:${repo.full_name}`);
    const res = await addRepoToRoom(activeRoom, repo, note, token);
    refreshRoomsFromStore(res.room.id);
    setStatusBanner({ type: res.ok ? 'ok' : 'err', text: res.message });
    setBusyAction('');
  };

  const handleRemoveMine = async (item: MergedSharedRepo) => {
    if (!activeRoom) return;
    setBusyAction(`rm:${item.key}`);
    const res = await removeRepoFromRoom(activeRoom, item.repo.full_name, token);
    refreshRoomsFromStore(res.room.id);
    setStatusBanner({ type: res.ok ? 'ok' : 'err', text: res.message });
    setBusyAction('');
  };

  const handleSaveInlineNote = async (fullName: string) => {
    if (!activeRoom) return;
    setBusyAction(`note:${fullName}`);
    const res = await updateRepoNoteInRoom(activeRoom, fullName, noteDraft, token);
    refreshRoomsFromStore(res.room.id);
    setStatusBanner({ type: res.ok ? 'ok' : 'err', text: res.message });
    setEditingNoteKey(null);
    setNoteDraft('');
    setBusyAction('');
  };

  const handleDeleteRoom = (roomId: string) => {
    const next = deleteSharedRoomLocal(roomId);
    setRooms(next);
    setActiveRoomId(next[0]?.id || '');
    setStatusBanner({ type: 'ok', text: 'Removed room from this device (your GitHub Gist stays untouched).' });
  };

  return (
    <div className="space-y-4">
      {/* ── Explainer + Top Room Controls ── */}
      <div className="p-4 rounded-xl border border-themeline bg-surface shadow-sm space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-start gap-2.5">
            <div className="p-2 rounded-xl bg-action-soft text-action border border-action-border flex-shrink-0">
              <Users className="w-4 h-4" />
            </div>
            <div>
              <h3 className="text-sm font-display font-bold text-txt-primary">
                Shared Watch Rooms · Collaborate with a Friend
              </h3>
              <p className="text-xs text-txt-muted mt-0.5">
                Watch repositories together using private paired GitHub Gist codes — zero external server, private by default.
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              onClick={() => setSetupMode((m) => (m === 'create' ? 'none' : 'create'))}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-mono bg-action text-txt-inverse font-semibold hover:opacity-90"
            >
              <Plus className="w-3.5 h-3.5" />
              <span>New Room</span>
            </button>
            <button
              onClick={() => setSetupMode((m) => (m === 'join' ? 'none' : 'join'))}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-mono bg-surface-active hover:bg-surface border border-themeline text-txt-primary"
            >
              <UserPlus className="w-3.5 h-3.5 text-action" />
              <span>Join Friend's Code</span>
            </button>
            {token ? (
              <button
                onClick={handleRestoreFromGithub}
                disabled={Boolean(busyAction)}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-mono bg-surface-active hover:bg-surface border border-themeline text-txt-secondary disabled:opacity-50"
                title="Sync Shared Rooms created on another device (Android / Desktop)"
              >
                <DownloadCloud className="w-3.5 h-3.5 text-action" />
                <span>Restore Rooms</span>
              </button>
            ) : (
              onOpenTokenModal && (
                <button
                  onClick={onOpenTokenModal}
                  className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-mono bg-surface-active border border-action-border text-action"
                >
                  <Key className="w-3.5 h-3.5" />
                  <span>Connect Token to Reply</span>
                </button>
              )
            )}
          </div>
        </div>

        {/* Create or Join Form */}
        {setupMode === 'create' && (
          <div className="p-3 rounded-xl bg-surface-active border border-themeline flex flex-wrap items-center gap-2">
            <input
              type="text"
              value={newRoomName}
              onChange={(e) => setNewRoomName(e.target.value)}
              placeholder="Room name (e.g. Weekend AI Stack)"
              className="flex-1 min-w-[200px] bg-surface border border-themeline rounded-lg px-3 py-1.5 text-xs text-txt-primary focus:outline-none focus:border-action"
            />
            <button
              onClick={handleCreateRoom}
              disabled={busyAction === 'create'}
              className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg text-xs font-mono bg-action text-txt-inverse font-semibold disabled:opacity-50"
            >
              {busyAction === 'create' && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
              <span>Create Secret Code</span>
            </button>
            <button
              onClick={() => setSetupMode('none')}
              className="p-1.5 text-txt-muted hover:text-txt-primary"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        )}

        {setupMode === 'join' && (
          <div className="p-3 rounded-xl bg-surface-active border border-themeline flex flex-wrap items-center gap-2">
            <input
              type="text"
              value={joinCodeInput}
              onChange={(e) => setJoinCodeInput(e.target.value)}
              placeholder="Paste friend's code (ogv-room:v1:...) or gist.github.com URL"
              className="flex-1 min-w-[240px] bg-surface border border-themeline rounded-lg px-3 py-1.5 text-xs font-mono text-txt-primary focus:outline-none focus:border-action"
            />
            <button
              onClick={handleJoinRoom}
              disabled={busyAction === 'join' || !joinCodeInput.trim()}
              className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg text-xs font-mono bg-action text-txt-inverse font-semibold disabled:opacity-50"
            >
              {busyAction === 'join' && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
              <span>Join Room</span>
            </button>
            <button
              onClick={() => setSetupMode('none')}
              className="p-1.5 text-txt-muted hover:text-txt-primary"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        )}

        {/* Room Switcher Chips */}
        {rooms.length > 0 && (
          <div className="flex flex-wrap items-center gap-2 pt-1">
            {rooms.map((rm) => {
              const active = activeRoom?.id === rm.id;
              const mergedLen = mergeSharedRoomItems(rm).length;
              return (
                <div
                  key={rm.id}
                  className={`flex items-center gap-1.5 px-3 py-1.5 rounded-xl border text-xs font-mono cursor-pointer transition-all ${
                    active
                      ? 'bg-action-soft border-action text-txt-primary font-bold shadow-sm'
                      : 'bg-surface-active/60 border-themeline text-txt-secondary hover:text-txt-primary'
                  }`}
                  onClick={() => setActiveRoomId(rm.id)}
                >
                  <span>{rm.roomName}</span>
                  <span className="text-[10px] px-1.5 py-0.5 rounded bg-surface text-action">
                    {mergedLen}
                  </span>
                  {active && (
                    <button
                      onClick={(e) => {
                        e.stopPropagation();
                        handleDeleteRoom(rm.id);
                      }}
                      className="ml-1 text-txt-muted hover:text-rose-500"
                      title="Remove room from this device"
                    >
                      <X className="w-3 h-3" />
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        )}

        {statusBanner && (
          <div
            className={`flex items-center gap-2 px-3 py-2 rounded-lg text-xs font-mono border ${
              statusBanner.type === 'ok'
                ? 'bg-emerald-500/10 border-emerald-500/25 text-emerald-500'
                : 'bg-rose-500/10 border-rose-500/25 text-rose-500'
            }`}
          >
            {statusBanner.type === 'ok' ? (
              <Check className="w-3.5 h-3.5 flex-shrink-0" />
            ) : (
              <AlertCircle className="w-3.5 h-3.5 flex-shrink-0" />
            )}
            <span>{statusBanner.text}</span>
          </div>
        )}
      </div>

      {/* ── Empty Walkthrough (First-time Friendly) ── */}
      {!activeRoom ? (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="p-5 rounded-2xl bg-surface border border-themeline space-y-2.5">
            <span className="text-[10px] font-mono uppercase font-bold text-action">
              Step 1 · Host a Shared List
            </span>
            <h4 className="text-sm font-display font-bold text-txt-primary">
              Start Watching Together
            </h4>
            <p className="text-xs text-txt-muted leading-relaxed">
              Create an unlisted Secret Gist room and send your Room Code to a friend. Your private bookmarks stay untouched — only repos you add here are shared.
            </p>
            <button
              onClick={() => setSetupMode('create')}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-action text-txt-inverse text-xs font-mono font-semibold"
            >
              <Plus className="w-3.5 h-3.5" />
              <span>Create My Room Code</span>
            </button>
          </div>

          <div className="p-5 rounded-2xl bg-surface border border-themeline space-y-2.5">
            <span className="text-[10px] font-mono uppercase font-bold text-action">
              Step 2 · Pair with a Friend
            </span>
            <h4 className="text-sm font-display font-bold text-txt-primary">
              Join Using Their Code
            </h4>
            <p className="text-xs text-txt-muted leading-relaxed">
              Got an <code className="px-1 py-0.5 rounded bg-surface-active">ogv-room:v1:...</code> code from a friend? Join to see everything they're watching and link your reply code for two-way notes.
            </p>
            <button
              onClick={() => setSetupMode('join')}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-surface-active border border-themeline text-txt-primary text-xs font-mono font-semibold"
            >
              <UserPlus className="w-3.5 h-3.5 text-action" />
              <span>Paste Friend's Code</span>
            </button>
          </div>
        </div>
      ) : (
        <>
          {/* ── Active Room Pairing Bar ── */}
          <div className="p-4 rounded-xl bg-surface border border-themeline shadow-sm space-y-3">
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-3 items-center">
              {/* Your Half */}
              <div className="lg:col-span-5 p-3 rounded-xl bg-surface-active/60 border border-themeline flex items-center justify-between gap-2">
                <div className="min-w-0">
                  <span className="text-[10px] font-mono uppercase text-txt-muted block">
                    Your Half ({activeRoom.myLabel} · {activeRoom.myItems.length} repos)
                  </span>
                  {activeRoom.myGistId ? (
                    <span className="text-xs font-mono text-txt-primary truncate block">
                      {formatSharedRoomCode(activeRoom.myGistId)}
                    </span>
                  ) : (
                    <span className="text-xs text-amber-500">Not published yet (read-only)</span>
                  )}
                </div>
                {activeRoom.myGistId ? (
                  <button
                    onClick={() => handleCopyCode(activeRoom.myGistId!)}
                    className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-surface hover:bg-surface-hover border border-themeline text-xs font-mono text-txt-primary flex-shrink-0"
                  >
                    {copiedCode ? <Check className="w-3.5 h-3.5 text-emerald-500" /> : <Copy className="w-3.5 h-3.5 text-action" />}
                    <span>{copiedCode ? 'Copied' : 'Copy Code'}</span>
                  </button>
                ) : (
                  <button
                    onClick={handleGenerateMyHalf}
                    disabled={busyAction === 'publish'}
                    className="px-2.5 py-1.5 rounded-lg bg-action text-txt-inverse text-xs font-mono font-semibold flex-shrink-0"
                  >
                    Publish My Code
                  </button>
                )}
              </div>

              {/* Friend's Half */}
              <div className="lg:col-span-5 p-3 rounded-xl bg-surface-active/60 border border-themeline">
                {activeRoom.friendGistId && !editingFriendLink ? (
                  <div className="flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <span className="text-[10px] font-mono uppercase text-txt-muted block">
                        Friend Linked (@{activeRoom.friendLabel} · {activeRoom.friendItems.length} repos)
                      </span>
                      <span className="text-xs font-mono text-txt-primary truncate block">
                        {formatSharedRoomCode(activeRoom.friendGistId)}
                      </span>
                    </div>
                    <button
                      onClick={() => {
                        setLinkFriendInput(activeRoom.friendGistId ? formatSharedRoomCode(activeRoom.friendGistId) : '');
                        setEditingFriendLink(true);
                      }}
                      className="px-2.5 py-1.5 rounded-lg bg-surface border border-themeline text-xs font-mono text-txt-secondary flex-shrink-0"
                    >
                      Change
                    </button>
                  </div>
                ) : (
                  <div className="flex items-center gap-1.5">
                    <input
                      type="text"
                      value={linkFriendInput}
                      onChange={(e) => setLinkFriendInput(e.target.value)}
                      placeholder="Paste friend's code to merge..."
                      className="flex-1 min-w-0 bg-surface border border-themeline rounded-lg px-2.5 py-1.5 text-xs font-mono text-txt-primary focus:outline-none focus:border-action"
                    />
                    <button
                      onClick={handleLinkFriend}
                      disabled={busyAction === 'link' || !linkFriendInput.trim()}
                      className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-action text-txt-inverse text-xs font-mono font-semibold disabled:opacity-50"
                    >
                      <Link2 className="w-3.5 h-3.5" />
                      <span>Pair</span>
                    </button>
                    {editingFriendLink && (
                      <button onClick={() => setEditingFriendLink(false)} className="p-1 text-txt-muted">
                        <X className="w-3.5 h-3.5" />
                      </button>
                    )}
                  </div>
                )}
              </div>

              {/* Sync Button */}
              <div className="lg:col-span-2 flex lg:justify-end">
                <button
                  onClick={handleSyncRoom}
                  disabled={busyAction === 'sync'}
                  className="w-full lg:w-auto flex items-center justify-center gap-1.5 px-4 py-2.5 rounded-xl bg-action text-txt-inverse text-xs font-mono font-bold shadow-sm hover:opacity-90 disabled:opacity-50"
                >
                  <RefreshCw className={`w-3.5 h-3.5 ${busyAction === 'sync' ? 'animate-spin' : ''}`} />
                  <span>Sync Both</span>
                </button>
              </div>
            </div>

            {/* Add Repository Bar */}
            <div className="pt-2 border-t border-themeline flex flex-wrap items-center gap-2">
              <input
                type="text"
                value={repoInput}
                onChange={(e) => setRepoInput(e.target.value)}
                placeholder="Add repo (e.g. ollama/ollama or GitHub URL)"
                className="flex-1 min-w-[200px] bg-surface-active border border-themeline rounded-lg px-3 py-1.5 text-xs font-mono text-txt-primary focus:outline-none focus:border-action"
              />
              <input
                type="text"
                value={repoNoteInput}
                onChange={(e) => setRepoNoteInput(e.target.value)}
                placeholder="Optional note for friend..."
                className="w-full sm:w-56 bg-surface-active border border-themeline rounded-lg px-3 py-1.5 text-xs text-txt-primary focus:outline-none focus:border-action"
              />
              <button
                onClick={handleAddBySlug}
                disabled={busyAction === 'add' || !repoInput.trim()}
                className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg bg-action text-txt-inverse text-xs font-mono font-semibold disabled:opacity-50"
              >
                {busyAction === 'add' ? <Loader2 className="w-3.5 h-3.5 animate-spin" /> : <Plus className="w-3.5 h-3.5" />}
                <span>Watch Together</span>
              </button>
              <button
                onClick={() => {
                  const next = !showVaultPicker;
                  setShowVaultPicker(next);
                  if (next) onRequestLoadStarred?.();
                }}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-surface-active hover:bg-surface border border-themeline text-xs font-mono text-txt-primary"
              >
                <BookmarkPlus className="w-3.5 h-3.5 text-action" />
                <span>{showVaultPicker ? 'Close Picker' : 'Pick from Vault'}</span>
              </button>
            </div>

            {/* Inline Quick Picker from Bookmarks / Starred */}
            {showVaultPicker && (
              <div className="p-3 rounded-xl bg-surface-active/80 border border-themeline space-y-2">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-semibold text-txt-primary">
                    Quick-add from your Vault & Starred Repos ({vaultPickerRepos.length})
                  </span>
                  <input
                    type="text"
                    value={pickerSearch}
                    onChange={(e) => setPickerSearch(e.target.value)}
                    placeholder="Filter..."
                    className="w-48 bg-surface border border-themeline rounded-lg px-2.5 py-1 text-xs text-txt-primary focus:outline-none"
                  />
                </div>
                <div className="max-h-48 overflow-y-auto grid grid-cols-1 md:grid-cols-2 gap-2">
                  {vaultPickerRepos.slice(0, 30).map((r) => {
                    const alreadyMine = activeRoom.myItems.some(
                      (i) => i.repo.full_name.toLowerCase() === r.full_name.toLowerCase()
                    );
                    return (
                      <div
                        key={r.full_name}
                        className="p-2 rounded-lg bg-surface border border-themeline flex items-center justify-between gap-2"
                      >
                        <div className="min-w-0">
                          <div className="text-xs font-mono font-bold text-txt-primary truncate">{r.full_name}</div>
                          <div className="text-[11px] text-txt-muted truncate">{r.description || 'Repository'}</div>
                        </div>
                        <button
                          onClick={() => handleQuickAddRepo(r)}
                          disabled={alreadyMine || busyAction === `add:${r.full_name}`}
                          className={`px-2.5 py-1 rounded-md text-[11px] font-mono font-semibold flex-shrink-0 ${
                            alreadyMine
                              ? 'bg-emerald-500/10 text-emerald-500'
                              : 'bg-action text-txt-inverse'
                          }`}
                        >
                          {alreadyMine ? 'Added' : '+ Add'}
                        </button>
                      </div>
                    );
                  })}
                  {vaultPickerRepos.length === 0 && (
                    <p className="text-xs text-txt-muted col-span-2 py-2">
                      No bookmarks or starred repos loaded yet — add any `owner/repo` above!
                    </p>
                  )}
                </div>
              </div>
            )}
          </div>

          {/* ── Filter Bar ── */}
          <div className="flex flex-wrap items-center justify-between gap-3 px-4 py-2.5 bg-surface border border-themeline rounded-xl shadow-sm">
            <div className="flex flex-wrap items-center gap-1.5">
              {([
                { id: 'all', label: `All (${counts.all})` },
                { id: 'both', label: `Watching Together (${counts.both})` },
                { id: 'mine', label: `Yours (${counts.mine})` },
                { id: 'friend', label: `@${activeRoom.friendLabel} (${counts.friend})` },
              ] as const).map((tab) => (
                <button
                  key={tab.id}
                  onClick={() => setFilterMode(tab.id)}
                  className={`px-2.5 py-1 rounded-lg text-xs font-mono border transition-all ${
                    filterMode === tab.id
                      ? 'bg-action text-txt-inverse border-action font-bold'
                      : 'bg-surface-active text-txt-secondary border-themeline hover:text-txt-primary'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>
            <div className="relative w-full sm:w-64">
              <Search className="w-3.5 h-3.5 absolute left-2.5 top-1/2 -translate-y-1/2 text-txt-muted" />
              <input
                type="text"
                value={searchText}
                onChange={(e) => setSearchText(e.target.value)}
                placeholder="Search shared repos & notes..."
                className="w-full pl-8 pr-3 py-1 text-xs bg-surface-active border border-themeline rounded-lg text-txt-primary focus:outline-none focus:border-action"
              />
            </div>
          </div>

          {/* ── Combined Watchlist Cards ── */}
          <div className="space-y-3 pb-16">
            {filteredItems.length === 0 ? (
              <div className="text-center py-14 bg-surface border border-themeline rounded-2xl p-6">
                <Users className="w-10 h-10 text-txt-muted/40 mx-auto mb-2" />
                <h4 className="text-sm font-display font-bold text-txt-primary">
                  {counts.all === 0 ? 'This Shared Room is Empty' : 'No Matching Shared Repositories'}
                </h4>
                <p className="text-xs text-txt-muted max-w-md mx-auto mt-1">
                  Add any GitHub repo (`owner/repo`) or pick from your Vault above, then copy your Room Code to invite your friend!
                </p>
              </div>
            ) : (
              filteredItems.map((item) => {
                const isEditing = editingNoteKey === item.key;
                const savedLocally = isInVault(item.repo);
                return (
                  <div
                    key={item.key}
                    className="p-4 rounded-xl bg-surface hover:bg-surface-hover border border-themeline hover:border-action-border transition-all shadow-sm space-y-2.5"
                  >
                    <div className="flex flex-wrap items-start justify-between gap-3">
                      <div
                        onClick={() => onSelectRepo(item.repo)}
                        className="flex items-start gap-3 min-w-0 flex-1 cursor-pointer"
                      >
                        <img
                          src={item.repo.owner.avatar_url}
                          alt={item.repo.owner.login}
                          className="w-10 h-10 rounded-xl ring-1 ring-themeline bg-surface-active flex-shrink-0"
                        />
                        <div className="min-w-0 flex-1">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="text-sm font-display font-bold text-txt-primary hover:text-action truncate">
                              {item.repo.full_name}
                            </span>
                            {item.status === 'both' ? (
                              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-mono font-bold bg-emerald-500/15 text-emerald-500 border border-emerald-500/30">
                                <Sparkles className="w-2.5 h-2.5" />
                                Watching Together
                              </span>
                            ) : item.status === 'mine' ? (
                              <span className="px-2 py-0.5 rounded-full text-[10px] font-mono bg-action-soft text-action border border-action-border">
                                Added by You
                              </span>
                            ) : (
                              <span className="px-2 py-0.5 rounded-full text-[10px] font-mono bg-amber-500/15 text-amber-500 border border-amber-500/30">
                                Added by @{activeRoom.friendLabel}
                              </span>
                            )}
                          </div>
                          <p className="text-xs text-txt-secondary line-clamp-2 mt-0.5">
                            {item.repo.description || 'No description provided.'}
                          </p>
                        </div>
                      </div>

                      <div className="flex flex-wrap items-center gap-1.5 flex-shrink-0">
                        {!item.inMine && (
                          <button
                            onClick={() => handleQuickAddRepo(item.repo)}
                            className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-action text-txt-inverse text-xs font-mono font-semibold"
                          >
                            <Plus className="w-3.5 h-3.5" />
                            <span>Watch Too</span>
                          </button>
                        )}
                        {!savedLocally && (
                          <button
                            onClick={() => onSaveToVault(item.repo)}
                            className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-surface-active border border-themeline text-xs font-mono text-txt-primary"
                            title="Save to your personal Vault bookmarks"
                          >
                            <BookmarkPlus className="w-3.5 h-3.5 text-action" />
                            <span>Save</span>
                          </button>
                        )}
                        <button
                          onClick={() => onSelectRepo(item.repo)}
                          className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-surface-active border border-themeline text-xs font-mono text-txt-primary"
                        >
                          <BookOpen className="w-3.5 h-3.5 text-action" />
                          <span>README</span>
                        </button>
                        <div className="flex items-center gap-1 text-xs font-mono font-bold text-star bg-star-bg border border-star-border px-2 py-1 rounded-lg">
                          <Star className="w-3 h-3 fill-current text-star" />
                          <span>{item.repo.stargazers_count.toLocaleString()}</span>
                        </div>
                        {item.inMine && (
                          <button
                            onClick={() => handleRemoveMine(item)}
                            className="p-1.5 text-txt-muted hover:text-rose-500 rounded-lg border border-themeline"
                            title="Remove from your half of the Shared Room"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        )}
                      </div>
                    </div>

                    {/* Combined Friends Notes */}
                    <div className="pl-13 flex flex-wrap items-center gap-2 text-xs">
                      {item.friendItem?.note && (
                        <div className="px-2.5 py-1 rounded-lg bg-surface-active border border-themeline text-txt-secondary">
                          <strong className="text-txt-primary font-mono">@{activeRoom.friendLabel}:</strong>{' '}
                          {item.friendItem.note}
                        </div>
                      )}
                      {item.myItem?.note && !isEditing && (
                        <div className="px-2.5 py-1 rounded-lg bg-action-soft border border-action-border text-txt-primary">
                          <strong className="font-mono">You:</strong> {item.myItem.note}
                        </div>
                      )}
                      {item.inMine && !isEditing && (
                        <button
                          onClick={() => {
                            setEditingNoteKey(item.key);
                            setNoteDraft(item.myItem?.note || '');
                          }}
                          className="inline-flex items-center gap-1 text-[11px] font-mono text-txt-muted hover:text-action"
                        >
                          <MessageSquare className="w-3 h-3" />
                          <span>{item.myItem?.note ? 'Edit Note' : 'Add Note'}</span>
                        </button>
                      )}
                    </div>

                    {isEditing && (
                      <div className="flex items-center gap-2 pt-1">
                        <input
                          type="text"
                          value={noteDraft}
                          onChange={(e) => setNoteDraft(e.target.value)}
                          placeholder="Leave a note for your friend..."
                          className="flex-1 bg-surface-active border border-action-border rounded-lg px-3 py-1.5 text-xs text-txt-primary focus:outline-none"
                        />
                        <button
                          onClick={() => handleSaveInlineNote(item.repo.full_name)}
                          className="px-3 py-1.5 rounded-lg bg-action text-txt-inverse text-xs font-mono font-semibold"
                        >
                          Save Note
                        </button>
                        <button
                          onClick={() => setEditingNoteKey(null)}
                          className="px-2.5 py-1.5 rounded-lg bg-surface-active text-xs font-mono text-txt-muted"
                        >
                          Cancel
                        </button>
                      </div>
                    )}
                  </div>
                );
              })
            )}
          </div>
        </>
      )}
    </div>
  );
};
