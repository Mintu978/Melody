import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Loader2, Music2, Search, LogIn, LogOut } from 'lucide-react';
import { onAuthStateChanged } from 'firebase/auth';
import { auth, isFirebaseConfigured, signInWithGoogle, signOutAccount } from './firebaseConfig';
import { runAutoSeeder, TARGET_SONG_COUNT } from './services/autoSeeder';
import { CATEGORIES, fetchSongsPage } from './services/songsApi';
import { SongCard } from './components/SongCard';
import { YouTubeAudioPlayer } from './components/YouTubeAudioPlayer';
import { SeederStatusBadge } from './components/SeederStatusBadge';

export default function App() {
  const [user, setUser] = useState(null);
  const [songs, setSongs] = useState([]);
  const [category, setCategory] = useState('All');
  const [searchInput, setSearchInput] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [cursor, setCursor] = useState(null);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(false);
  const [currentSong, setCurrentSong] = useState(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [seederStatus, setSeederStatus] = useState({
    visible: false,
    running: false,
    completed: false,
    totalSynced: 0,
    targetCount: TARGET_SONG_COUNT,
  });

  const abortRef = useRef(null);

  // Track Firebase auth state (needed for admin background seeding writes)
  useEffect(() => {
    if (!auth) return undefined;
    return onAuthStateChanged(auth, (nextUser) => setUser(nextUser));
  }, []);

  // Debounce search input (350ms) to keep low-end devices responsive
  useEffect(() => {
    const id = window.setTimeout(() => setDebouncedQuery(searchInput.trim().toLowerCase()), 350);
    return () => window.clearTimeout(id);
  }, [searchInput]);

  const loadPage = useCallback(async (selectedCategory, nextCursor = null, replace = false) => {
    if (!isFirebaseConfigured) return;
    setLoading(true);
    try {
      const result = await fetchSongsPage({ category: selectedCategory, cursor: nextCursor });
      setSongs((prev) => {
        if (replace) return result.songs;
        const seen = new Set(prev.map((s) => s.youtubeId));
        return [...prev, ...result.songs.filter((s) => !seen.has(s.youtubeId))];
      });
      setCursor(result.nextCursor);
      setHasMore(result.hasMore);
    } finally {
      setLoading(false);
    }
  }, []);

  // Initial paginated fetch (20 songs) when category changes
  useEffect(() => {
    loadPage(category, null, true);
  }, [category, loadPage]);

  // 100% AUTOMATIC ZERO-CLICK BACKGROUND SEEDING on startup (and when admin signs in)
  useEffect(() => {
    if (!isFirebaseConfigured) return undefined;
    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;

    runAutoSeeder({
      signal: controller.signal,
      onProgress: (patch) => setSeederStatus((prev) => ({ ...prev, ...patch })),
      onBatchSaved: () => loadPage(category, null, true),
    });

    return () => controller.abort();
  }, [user?.uid, category, loadPage]);

  const visibleSongs = useMemo(() => {
    if (!debouncedQuery) return songs;
    return songs.filter(
      (s) =>
        s.title.toLowerCase().includes(debouncedQuery) ||
        s.artist.toLowerCase().includes(debouncedQuery) ||
        s.category.toLowerCase().includes(debouncedQuery)
    );
  }, [songs, debouncedQuery]);

  const playNext = useCallback(() => {
    if (visibleSongs.length === 0) return;
    const idx = visibleSongs.findIndex((s) => s.youtubeId === currentSong?.youtubeId);
    setCurrentSong(visibleSongs[(idx + 1) % visibleSongs.length]);
  }, [visibleSongs, currentSong]);

  const playPrev = useCallback(() => {
    if (visibleSongs.length === 0) return;
    const idx = visibleSongs.findIndex((s) => s.youtubeId === currentSong?.youtubeId);
    const prevIdx = idx <= 0 ? visibleSongs.length - 1 : idx - 1;
    setCurrentSong(visibleSongs[prevIdx]);
  }, [visibleSongs, currentSong]);

  return (
    <div className="min-h-screen bg-[#0E0E10] pb-28 text-white">
      <header className="sticky top-0 z-20 border-b border-[#26262E] bg-[#0E0E10]/95 px-4 py-3">
        <div className="mx-auto flex max-w-5xl items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-full bg-[#1DB954] text-[#0A0D0B]">
              <Music2 className="h-5 w-5" />
            </div>
            <div>
              <h1 className="text-lg font-bold leading-none">Melody</h1>
              <p className="text-[11px] text-[#B3B3C0]">Ethiopian &amp; Amharic Music</p>
            </div>
          </div>

          <div className="relative hidden max-w-sm flex-1 sm:block">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#7D7D8C]" />
            <input
              type="search"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Search songs, artists, Tizita..."
              className="w-full rounded-full border border-[#26262E] bg-[#18181C] py-2 pl-9 pr-4 text-sm text-white placeholder:text-[#7D7D8C] focus:border-[#1DB954] focus:outline-none"
            />
          </div>

          {user ? (
            <button
              type="button"
              onClick={() => signOutAccount()}
              className="flex items-center gap-1.5 rounded-full border border-[#26262E] bg-[#18181C] px-3 py-1.5 text-xs font-medium text-[#B3B3C0] hover:text-white"
            >
              <LogOut className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">Sign Out</span>
            </button>
          ) : (
            <button
              type="button"
              onClick={() => signInWithGoogle()}
              className="flex items-center gap-1.5 rounded-full bg-[#1DB954] px-3.5 py-1.5 text-xs font-bold text-[#0A0D0B] hover:bg-[#1ED760]"
            >
              <LogIn className="h-3.5 w-3.5" />
              <span>Sign In</span>
            </button>
          )}
        </div>

        <div className="relative mx-auto mt-2.5 max-w-5xl sm:hidden">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#7D7D8C]" />
          <input
            type="search"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            placeholder="Search songs, artists, Tizita..."
            className="w-full rounded-full border border-[#26262E] bg-[#18181C] py-2 pl-9 pr-4 text-sm text-white placeholder:text-[#7D7D8C] focus:border-[#1DB954] focus:outline-none"
          />
        </div>
      </header>

      <main className="mx-auto max-w-5xl px-4 py-4">
        {!isFirebaseConfigured && (
          <div className="mb-4 rounded-xl border border-amber-500/40 bg-[#18181C] p-4 text-sm text-[#B3B3C0]">
            Add your <code className="text-white">VITE_FIREBASE_*</code> and{' '}
            <code className="text-white">VITE_YOUTUBE_API_KEY</code> values to <code className="text-white">.env</code>{' '}
            to enable streaming and zero-click automatic seeding.
          </div>
        )}

        <nav className="mb-4 flex gap-2 overflow-x-auto pb-1">
          {CATEGORIES.map((cat) => {
            const active = category === cat;
            return (
              <button
                key={cat}
                type="button"
                onClick={() => setCategory(cat)}
                className={`shrink-0 rounded-full px-4 py-1.5 text-xs font-semibold transition-colors ${
                  active
                    ? 'bg-[#1DB954] text-[#0A0D0B]'
                    : 'border border-[#26262E] bg-[#18181C] text-[#B3B3C0] hover:text-white'
                }`}
              >
                {cat}
              </button>
            );
          })}
        </nav>

        <div className="grid gap-2.5 sm:grid-cols-2">
          {visibleSongs.map((song) => (
            <SongCard
              key={song.youtubeId}
              song={song}
              isActive={currentSong?.youtubeId === song.youtubeId}
              isPlaying={isPlaying}
              onSelect={setCurrentSong}
            />
          ))}
        </div>

        {loading && visibleSongs.length === 0 && (
          <div className="flex items-center justify-center py-16 text-sm text-[#B3B3C0]">
            <Loader2 className="mr-2 h-4 w-4 animate-spin text-[#1DB954]" />
            Loading songs...
          </div>
        )}

        {!loading && visibleSongs.length === 0 && isFirebaseConfigured && (
          <div className="rounded-xl border border-[#26262E] bg-[#18181C] py-14 text-center text-sm text-[#B3B3C0]">
            {seederStatus.running
              ? 'Automatic seeding is importing Amharic songs in the background. Songs will appear momentarily.'
              : 'No songs found for this filter yet.'}
          </div>
        )}

        {hasMore && (
          <div className="mt-6 flex justify-center">
            <button
              type="button"
              disabled={loading}
              onClick={() => loadPage(category, cursor, false)}
              className="flex items-center gap-2 rounded-full border border-[#26262E] bg-[#18181C] px-6 py-2.5 text-xs font-semibold text-white hover:bg-[#222228] disabled:opacity-60"
            >
              {loading && <Loader2 className="h-3.5 w-3.5 animate-spin text-[#1DB954]" />}
              Load More (20 songs)
            </button>
          </div>
        )}
      </main>

      <SeederStatusBadge status={seederStatus} />

      <YouTubeAudioPlayer
        song={currentSong}
        onNext={playNext}
        onPrev={playPrev}
        onPlayingChange={setIsPlaying}
      />
    </div>
  );
}
