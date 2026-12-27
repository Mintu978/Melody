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

export const ETHIOPIAN_CHANNELS = [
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
  '@AddisZema',
  '@EthioGospel',
  '@MezmurTube',
  '@SodereMusic',
  '@EthioJazzClub',
  '@AmharicOldies',
];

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
  const attempts =
    handle.startsWith('UC') && handle.length >= 20
      ? [{ part: 'contentDetails,snippet', id: handle, key: apiKey }]
      : [
          { part: 'contentDetails,snippet', forHandle: handle.startsWith('@') ? handle : `@${handle}`, key: apiKey },
          { part: 'contentDetails,snippet', forUsername: handle.replace(/^@/, ''), key: apiKey },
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
        channelTitle: decodeHtml(item?.snippet?.title || handle),
      };
    }
  }
  return { quotaExceeded: false, uploadsPlaylistId: null, channelTitle: handle };
}

async function loadCheckpoint() {
  const local = readLocalCheckpoint() || {};
  let remote = {};
  let remoteCount = 0;

  if (db) {
    try {
      const snap = await getDoc(doc(db, 'system', 'seederState'));
      if (snap.exists()) remote = snap.data() || {};
    } catch {
      // Public read fallback to localStorage if rules/offline prevent reading.
    }
    try {
      const countSnap = await getCountFromServer(collection(db, 'songs'));
      remoteCount = countSnap.data().count || 0;
    } catch {
      // Count aggregate fallback if unavailable.
    }
  }

  const remoteIdx = Number.isInteger(remote.currentChannelIndex) ? remote.currentChannelIndex : -1;
  const localIdx = Number.isInteger(local.currentChannelIndex) ? local.currentChannelIndex : 0;
  const useRemoteCursor = remoteIdx >= localIdx;

  const totalSynced = Math.max(remoteCount, remote.totalSynced || 0, local.totalSynced || 0);
  const completed = Boolean(remote.completed || local.completed || totalSynced >= TARGET_SONG_COUNT);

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
  };
}

async function saveCheckpoint(state, currentChannel = '') {
  const clean = {
    currentChannelIndex: Math.max(0, state.currentChannelIndex || 0),
    nextPageToken: state.nextPageToken || null,
    totalSynced: Math.max(0, state.totalSynced || 0),
    targetCount: TARGET_SONG_COUNT,
    completed: Boolean(state.completed),
    quotaExhaustedDate: state.quotaExhaustedDate || null,
    currentChannel: currentChannel.slice(0, 160),
    uploadsPlaylistCache: state.uploadsPlaylistCache || {},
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
export async function runAutoSeeder({ onProgress, onBatchSaved, signal } = {}) {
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

    if (state.quotaExhaustedDate === todayUtc()) {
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
        state.totalSynced += chunk.length;
        if (typeof onBatchSaved === 'function') onBatchSaved();
      }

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
      currentChannel: ETHIOPIAN_CHANNELS[state.currentChannelIndex] || '',
    });

    while (
      state.currentChannelIndex < ETHIOPIAN_CHANNELS.length &&
      state.totalSynced + batchBuffer.length < TARGET_SONG_COUNT &&
      !signal?.aborted
    ) {
      const handle = ETHIOPIAN_CHANNELS[state.currentChannelIndex];
      let playlistId = state.uploadsPlaylistCache[handle];
      let channelTitle = handle;

      if (!playlistId) {
        const resolved = await resolveUploadsPlaylistId(handle, youtubeApiKey);
        if (resolved.quotaExceeded) {
          await commitBuffer(handle, false, todayUtc());
          return;
        }
        if (!resolved.uploadsPlaylistId) {
          state.currentChannelIndex += 1;
          state.nextPageToken = null;
          await saveCheckpoint(state, handle);
          await sleep(150);
          continue;
        }
        playlistId = resolved.uploadsPlaylistId;
        channelTitle = resolved.channelTitle;
        state.uploadsPlaylistCache[handle] = playlistId;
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
          state.currentChannelIndex += 1;
          channelDone = true;
        }

        const reachedTarget = state.totalSynced + batchBuffer.length >= TARGET_SONG_COUNT;
        const reachedAllChannels = state.currentChannelIndex >= ETHIOPIAN_CHANNELS.length;

        if (batchBuffer.length >= BATCH_LIMIT || channelDone || reachedTarget || reachedAllChannels) {
          await commitBuffer(channelTitle, reachedTarget || reachedAllChannels, null);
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
    }

    if (!signal?.aborted) {
      const done =
        state.totalSynced + batchBuffer.length >= TARGET_SONG_COUNT ||
        state.currentChannelIndex >= ETHIOPIAN_CHANNELS.length;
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
