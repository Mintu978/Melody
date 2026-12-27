import {
  collection,
  doc,
  getCountFromServer,
  getDoc,
  serverTimestamp,
  setDoc,
  writeBatch,
} from 'firebase/firestore';
import { db, isFirebaseConfigured, youtubeApiKey } from '../firebaseConfig';

export const TARGET_SONG_COUNT = 10000;
const BATCH_LIMIT = 500;
const YT_API_BASE = 'https://www.googleapis.com/youtube/v3';
const LOCAL_STORAGE_KEY = 'melody_auto_seeder_state_v1';
const YOUTUBE_ID_REGEX = /^[a-zA-Z0-9_-]{6,20}$/;

export const ETHIOPIAN_PLAYLISTS = [
  'PLy65qis52RcDM0Jl39060p5p_ZYdtq4ga', // Best Ethiopian Music Collection (Nahom Records)
  'PLOBXfxVnty-F2zyqvZNtgkAqwup2hkfVY', // Most Watched Ethiopian Musics
  'PLa7cTcDG0P9MQ8lWQsvNi1E93SUF4Yt5s', // Ethiopian Slow Music Collection
  'PLSna4b0O06TlYpysONY6_r6Wank2SMCUj', // ethio old music lyrics
  'PL0i2i6_lGHZ99Rnjpbjsr9eZLQXk6aEEh', // ye bale zefen music collection
  'PLyULz33jL07Ra7ZXG-ive5RqgVFPlU2HQ', // Ethiopia Holiday Music
  'PLKgZFhWbdcgwKBlakD_MenSaWv2XAKvh-', // New 90's Ethiopian Cover Music
];

export const ETHIOPIAN_CHANNELS = [
  // Verified exact Ethiopian Music channel IDs (channels.list by id = 1 unit each)
  'UCIWrddtm3mFj24hPRvhxgmA', // Ethiopian Music
  'UC8iFawEstpy3_FMr-OUZDRQ', // Ethiopian Music official
  'UCOKsp8tI88-sp1kMX6kunLw', // Music Ethiopia
  'UCzojQBMzRiEIuZJXM7vYgpQ', // Ethiopian Music VEVO
  'UCTSWGHOSBbcLzjpZUAQzxrQ', // imajik music
  // Major Ethiopian & Amharic music labels & channels
  '@HopeMusicEthiopia',
  '@NahomRecordsInc',
  '@MinewShewaTube',
  '@DireTube',
  '@AdmasMusic',
  '@MusicEthiopia',
  '@EthiopianMusic',
  '@KanaMusicEthiopia',
  '@BilenMusic',
  '@Yegna',
  '@ZemaTube',
  '@YaredMusic',
  '@AbolTVMusic',
  '@MulugetaMezmur',
  '@DerejeMusic',
  '@AddisZema',
  '@EthioGospel',
  '@MezmurTube',
  '@SodereMusic',
  '@EthioJazzClub',
  '@AmharicOldies',
];

export const ETHIOPIAN_SEED_SOURCES = [...ETHIOPIAN_PLAYLISTS, ...ETHIOPIAN_CHANNELS];

let activeRun = false;

function todayUtc() {
  return new Date().toISOString().slice(0, 10);
}

function decodeHtml(text = '') {
  return text
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&#x27;/g, "'")
    .replace(/\s+/g, ' ')
    .trim();
}

function inferCategory(title, artist) {
  const combined = `${title} ${artist}`.toLowerCase();
  if (combined.includes('mezmur') || combined.includes('gospel') || combined.includes('መዝሙር')) {
    return 'Gospel';
  }
  if (combined.includes('tizita') || combined.includes('ትዝታ')) {
    return 'Tizita';
  }
  if (
    combined.includes('oldie') ||
    combined.includes('classic') ||
    combined.includes('የድሮ') ||
    combined.includes('197') ||
    combined.includes('198') ||
    combined.includes('199')
  ) {
    return 'Oldies';
  }
  if (combined.includes('eskista') || combined.includes('እስክስታ')) {
    return 'Eskista';
  }
  if (combined.includes('jazz')) {
    return 'Ethio-Jazz';
  }
  if (combined.includes('pop')) {
    return 'Pop';
  }
  return 'New Releases';
}

function pickThumbnail(thumbnails, videoId) {
  const url =
    thumbnails?.maxres?.url ||
    thumbnails?.standard?.url ||
    thumbnails?.high?.url ||
    thumbnails?.medium?.url ||
    thumbnails?.default?.url ||
    '';
  if (url.startsWith('https://') && url.length <= 500) return url;
  return `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;
}

function readLocalCheckpoint() {
  try {
    const raw = window.localStorage.getItem(LOCAL_STORAGE_KEY);
    if (!raw) return null;
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

function writeLocalCheckpoint(state) {
  try {
    window.localStorage.setItem(LOCAL_STORAGE_KEY, JSON.stringify(state));
  } catch {
    // Ignore storage quota errors on low-end devices.
  }
}

function isQuotaExceededError(status, payload) {
  if (status !== 403 && status !== 429) return false;
  const errors = payload?.error?.errors || [];
  return errors.some((e) => e.reason === 'quotaExceeded' || e.reason === 'dailyLimitExceeded');
}

async function ytGet(endpoint, params) {
  const url = new URL(`${YT_API_BASE}${endpoint}`);
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') {
      url.searchParams.set(k, String(v));
    }
  });
  const res = await fetch(url.toString());
  const data = await res.json().catch(() => ({}));
  return { ok: res.ok, status: res.status, data };
}

async function resolveUploadsPlaylistId(handle, apiKey) {
  const clean = String(handle || '').trim();
  const attempts =
    clean.startsWith('UC') && clean.length >= 20
      ? [{ part: 'contentDetails,snippet', id: clean, key: apiKey }]
      : [
          { part: 'contentDetails,snippet', forHandle: clean.startsWith('@') ? clean : `@${clean}`, key: apiKey },
          { part: 'contentDetails,snippet', forUsername: clean.replace(/^@/, ''), key: apiKey },
        ];

  for (const params of attempts) {
    const { ok, status, data } = await ytGet('/channels', params);
    if (isQuotaExceededError(status, data)) {
      return { quotaExceeded: true };
    }
    if (!ok) continue;
    const item = data?.items?.[0];
    const uploadsPlaylistId = item?.contentDetails?.relatedPlaylists?.uploads;
    if (uploadsPlaylistId) {
      return {
        quotaExceeded: false,
        uploadsPlaylistId,
        channelTitle: decodeHtml(item?.snippet?.title || clean),
      };
    }
  }
  return { quotaExceeded: false, uploadsPlaylistId: null, channelTitle: clean };
}

async function fetchServerSongCount() {
  if (!db) return null;
  try {
    const countSnap = await getCountFromServer(collection(db, 'songs'));
    return countSnap.data().count ?? null;
  } catch {
    return null;
  }
}

async function loadCheckpoint() {
  const local = readLocalCheckpoint() || {};
  let remote = {};

  if (db) {
    try {
      const snap = await getDoc(doc(db, 'system', 'seederState'));
      if (snap.exists()) remote = snap.data() || {};
    } catch {
      // Public read fallback to localStorage if rules/offline prevent reading.
    }
  }

  const remoteCount = await fetchServerSongCount();
  const remoteIdx = Number.isInteger(remote.currentChannelIndex) ? remote.currentChannelIndex : -1;
  const localIdx = Number.isInteger(local.currentChannelIndex) ? local.currentChannelIndex : 0;
  const useRemoteCursor = remoteIdx >= localIdx;

  const exhaustedSet = new Set([
    ...(Array.isArray(local.exhaustedSources) ? local.exhaustedSources : []),
    ...(Array.isArray(remote.exhaustedSources) ? remote.exhaustedSources : []),
  ]);

  // Trust Firestore aggregate count when available so inflated client counters cannot block seeding.
  const totalSynced =
    remoteCount !== null && remoteCount > 0
      ? remoteCount
      : Math.max(remote.totalSynced || 0, local.totalSynced || 0);
  // Never stay stuck on stale completed=true if Firestore still has fewer than TARGET_SONG_COUNT songs.
  const completed = totalSynced >= TARGET_SONG_COUNT;

  return {
    currentChannelIndex: useRemoteCursor ? remoteIdx : localIdx,
    nextPageToken: (useRemoteCursor ? remote.nextPageToken : local.nextPageToken) || null,
    totalSynced,
    completed,
    quotaExhaustedDate: remote.quotaExhaustedDate || local.quotaExhaustedDate || null,
    uploadsPlaylistCache: {
      ...(local.uploadsPlaylistCache || {}),
      ...(remote.uploadsPlaylistCache || {}),
    },
    exhaustedSources: [...exhaustedSet],
  };
}

async function saveCheckpoint(state, currentChannel = '') {
  const clean = {
    currentChannelIndex: Math.max(0, Math.min(500, state.currentChannelIndex || 0)),
    nextPageToken: state.nextPageToken ? String(state.nextPageToken).slice(0, 500) : null,
    totalSynced: Math.max(0, Math.min(100000, state.totalSynced || 0)),
    targetCount: TARGET_SONG_COUNT,
    completed: Boolean(state.completed),
    quotaExhaustedDate: state.quotaExhaustedDate ? String(state.quotaExhaustedDate).slice(0, 32) : null,
    currentChannel: String(currentChannel || '').slice(0, 160),
    uploadsPlaylistCache: state.uploadsPlaylistCache || {},
    exhaustedSources: Array.isArray(state.exhaustedSources) ? state.exhaustedSources.slice(0, 200) : [],
  };

  writeLocalCheckpoint(clean);

  if (!db) return;
  try {
    await setDoc(
      doc(db, 'system', 'seederState'),
      { ...clean, updatedAt: serverTimestamp() },
      { merge: true }
    );
  } catch {
    // Non-admin browsers keep local checkpoint without crashing playback.
  }
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * Zero-click automatic background YouTube -> Firestore seeder.
 * Starts automatically inside App.jsx useEffect without requiring any button click.
 * Uses ONLY channels.list (1 unit) and playlistItems.list (1 unit / 50 videos) — NEVER search.list.
 */
export async function runAutoSeeder({ onProgress, onBatchSaved, signal, forceResetQuota = false } = {}) {
  const emit = (patch) => {
    if (typeof onProgress === 'function') onProgress(patch);
  };

  if (activeRun) return;
  if (!isFirebaseConfigured || !db || !youtubeApiKey) {
    emit({
      visible: false,
      running: false,
      completed: false,
      totalSynced: 0,
      targetCount: TARGET_SONG_COUNT,
      reason: 'missing_env',
    });
    return;
  }

  activeRun = true;

  try {
    const state = await loadCheckpoint();
    const exhaustedSet = new Set(state.exhaustedSources || []);

    if (state.completed || state.totalSynced >= TARGET_SONG_COUNT) {
      emit({
        visible: false,
        running: false,
        completed: true,
        totalSynced: state.totalSynced,
        targetCount: TARGET_SONG_COUNT,
      });
      return;
    }

    if (!forceResetQuota && state.quotaExhaustedDate === todayUtc()) {
      emit({
        visible: true,
        running: false,
        completed: false,
        quotaPaused: true,
        totalSynced: state.totalSynced,
        targetCount: TARGET_SONG_COUNT,
      });
      return;
    }

    // Ensure newly added playlists/channel IDs are always picked up even if an older run finished the old list.
    state.currentChannelIndex = Math.max(0, Math.min(state.currentChannelIndex, ETHIOPIAN_SEED_SOURCES.length));
    const currentSource = ETHIOPIAN_SEED_SOURCES[state.currentChannelIndex];
    if (!currentSource || exhaustedSet.has(currentSource)) {
      const firstRemaining = ETHIOPIAN_SEED_SOURCES.findIndex((s) => !exhaustedSet.has(s));
      if (firstRemaining >= 0) {
        state.currentChannelIndex = firstRemaining;
        state.nextPageToken = null;
      }
    }

    const seenIds = new Set();
    let batchBuffer = [];

    const commitBuffer = async (channelName, completedFlag, quotaDate) => {
      if (batchBuffer.length > 0) {
        const chunk = batchBuffer;
        batchBuffer = [];
        const batch = writeBatch(db);
        const colRef = collection(db, 'songs');

        for (const song of chunk) {
          batch.set(doc(colRef, song.youtubeId), { ...song, addedAt: serverTimestamp() }, { merge: true });
        }

        await batch.commit();
        const serverCount = await fetchServerSongCount();
        state.totalSynced =
          serverCount !== null && serverCount > 0 ? serverCount : state.totalSynced + chunk.length;
        if (typeof onBatchSaved === 'function') onBatchSaved();
      }

      state.exhaustedSources = [...exhaustedSet];
      state.completed = Boolean(completedFlag || state.totalSynced >= TARGET_SONG_COUNT);
      state.quotaExhaustedDate = quotaDate || null;
      await saveCheckpoint(state, channelName);

      emit({
        visible: !state.completed,
        running: !state.completed && !state.quotaExhaustedDate,
        completed: state.completed,
        quotaPaused: Boolean(state.quotaExhaustedDate),
        totalSynced: state.totalSynced,
        targetCount: TARGET_SONG_COUNT,
        currentChannel: channelName,
      });
    };

    emit({
      visible: true,
      running: true,
      completed: false,
      quotaPaused: false,
      totalSynced: state.totalSynced,
      targetCount: TARGET_SONG_COUNT,
      currentChannel: ETHIOPIAN_SEED_SOURCES[state.currentChannelIndex] || '',
    });

    while (
      state.currentChannelIndex < ETHIOPIAN_SEED_SOURCES.length &&
      state.totalSynced + batchBuffer.length < TARGET_SONG_COUNT &&
      !signal?.aborted
    ) {
      const source = ETHIOPIAN_SEED_SOURCES[state.currentChannelIndex];
      if (exhaustedSet.has(source)) {
        state.currentChannelIndex += 1;
        state.nextPageToken = null;
        continue;
      }

      const isDirectPlaylist = source.startsWith('PL') && source.length >= 16;
      let playlistId = isDirectPlaylist ? source : state.uploadsPlaylistCache[source];
      let channelTitle = isDirectPlaylist ? 'Ethiopian Playlist' : source;

      if (!playlistId) {
        const resolved = await resolveUploadsPlaylistId(source, youtubeApiKey);
        if (resolved.quotaExceeded) {
          await commitBuffer(source, false, todayUtc());
          return;
        }
        if (!resolved.uploadsPlaylistId) {
          exhaustedSet.add(source);
          state.currentChannelIndex += 1;
          state.nextPageToken = null;
          state.exhaustedSources = [...exhaustedSet];
          await saveCheckpoint(state, source);
          await sleep(150);
          continue;
        }
        playlistId = resolved.uploadsPlaylistId;
        channelTitle = resolved.channelTitle;
        state.uploadsPlaylistCache[source] = playlistId;
      }

      let channelDone = false;

      while (
        !channelDone &&
        state.totalSynced + batchBuffer.length < TARGET_SONG_COUNT &&
        !signal?.aborted
      ) {
        const { ok, status, data } = await ytGet('/playlistItems', {
          part: 'snippet,contentDetails',
          playlistId,
          maxResults: 50,
          pageToken: state.nextPageToken || undefined,
          key: youtubeApiKey,
        });

        if (isQuotaExceededError(status, data)) {
          await commitBuffer(channelTitle, false, todayUtc());
          return;
        }
        if (!ok) {
          channelDone = true;
          break;
        }

        const items = data?.items || [];
        if (items.length === 0) {
          channelDone = true;
          break;
        }

        for (const item of items) {
          const snippet = item?.snippet || {};
          const details = item?.contentDetails || {};
          const vid = String(details.videoId || snippet?.resourceId?.videoId || '').trim();
          const title = decodeHtml(snippet.title || '');
          if (!YOUTUBE_ID_REGEX.test(vid)) continue;
          if (!title || title === 'Deleted video' || title === 'Private video') continue;
          if (seenIds.has(vid)) continue;
          seenIds.add(vid);

          const artist = decodeHtml(
            snippet.videoOwnerChannelTitle || snippet.channelTitle || channelTitle
          ).slice(0, 140);
          const category = inferCategory(title, artist);

          batchBuffer.push({
            youtubeId: vid,
            title: title.slice(0, 180),
            artist,
            thumbnail: pickThumbnail(snippet.thumbnails, vid),
            duration: '',
            durationMs: 0,
            category,
            tags: [category],
            publishedAt: String(details.videoPublishedAt || snippet.publishedAt || new Date().toISOString()).slice(0, 64),
            source: 'youtube',
            visibility: 'public',
          });

          if (state.totalSynced + batchBuffer.length >= TARGET_SONG_COUNT) break;
        }

        const nextToken = data?.nextPageToken || null;
        if (nextToken) {
          state.nextPageToken = nextToken;
        } else {
          state.nextPageToken = null;
          channelDone = true;
        }

        if (channelDone) {
          exhaustedSet.add(source);
          state.currentChannelIndex += 1;
        }

        const reachedTarget = state.totalSynced + batchBuffer.length >= TARGET_SONG_COUNT;
        const allSourcesExhausted = ETHIOPIAN_SEED_SOURCES.every((s) => exhaustedSet.has(s));

        if (batchBuffer.length >= BATCH_LIMIT || channelDone || reachedTarget || allSourcesExhausted) {
          await commitBuffer(channelTitle, reachedTarget || allSourcesExhausted, null);
        } else {
          emit({
            visible: true,
            running: true,
            completed: false,
            quotaPaused: false,
            totalSynced: state.totalSynced + batchBuffer.length,
            targetCount: TARGET_SONG_COUNT,
            currentChannel: channelTitle,
          });
        }

        await sleep(220);
      }

      if (channelDone && !exhaustedSet.has(source)) {
        exhaustedSet.add(source);
        state.currentChannelIndex += 1;
        state.nextPageToken = null;
      }
    }

    if (!signal?.aborted) {
      const done =
        state.totalSynced + batchBuffer.length >= TARGET_SONG_COUNT ||
        ETHIOPIAN_SEED_SOURCES.every((s) => exhaustedSet.has(s));
      await commitBuffer(done ? 'Complete' : '', done, null);
    }
  } catch (err) {
    console.warn('[AutoSeeder] Stopped cleanly:', err?.message || err);
    emit({
      visible: false,
      running: false,
      completed: false,
      error: err?.message || 'Background sync requires admin sign-in.',
    });
  } finally {
    activeRun = false;
  }
}
