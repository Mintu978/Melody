#!/usr/bin/env node
/**
 * Quota-Efficient YouTube -> Firestore Seeder for Amharic & Ethiopian Music
 *
 * Strategy:
 *   1. Uses `channels.list` (1 unit) to resolve each channel's "Uploads" playlist ID.
 *   2. Paginates `playlistItems.list` (1 unit per 50 videos) across major Ethiopian/Amharic
 *      music channels until ~TARGET_COUNT unique videos are gathered.
 *   3. Fetches duration, categoryId, and tags in batches of 50 using `videos.list` (1 unit / 50 videos).
 *   4. Only if uploads fall short of TARGET_COUNT and ENABLE_FALLBACK_SEARCH=true, runs
 *      capped `search.list` calls (100 units each, strictly bounded by MAX_SEARCH_CALLS)
 *      using fallback keywords (Amharic music, Tizita, Ethiopian gospel, Amharic oldies).
 *   5. Writes to Firestore using Batch Writes (max 500 docs/batch) with `youtubeId` as
 *      the document ID to prevent duplicates across runs.
 *
 * Usage:
 *   cp .env.example .env   # Fill in YOUTUBE_API_KEY and Firebase credentials
 *   npm install
 *   npm run seed:dry       # Verify resolved channels & sample payloads (no DB writes)
 *   npm run seed           # Run full seed into Firestore
 */

"use strict";

require("dotenv").config();

const fs = require("node:fs");
const path = require("node:path");
const axios = require("axios");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

// ---------------------------------------------------------------------------
// Configuration
// ---------------------------------------------------------------------------
const YOUTUBE_API_BASE = "https://www.googleapis.com/youtube/v3";
const FIRESTORE_BATCH_LIMIT = 500;
const YOUTUBE_PAGE_SIZE = 50;
const VIDEO_DETAILS_BATCH_SIZE = 50;
const YOUTUBE_ID_PATTERN = /^[a-zA-Z0-9_-]{6,20}$/;

const YOUTUBE_API_KEY = (process.env.YOUTUBE_API_KEY || "").trim();
const SONGS_COLLECTION = (process.env.SONGS_COLLECTION || "songs").trim();
const FIREBASE_PROJECT_ID = (process.env.FIREBASE_PROJECT_ID || "").trim() || undefined;
const FIREBASE_DATABASE_ID = (process.env.FIREBASE_DATABASE_ID || "(default)").trim();
const TARGET_COUNT = clampInt(process.env.TARGET_COUNT, 10000, 1, 50000);
const INCLUDE_DURATION = parseBool(process.env.INCLUDE_DURATION, true);
const ENABLE_FALLBACK_SEARCH = parseBool(process.env.ENABLE_FALLBACK_SEARCH, true);
const MAX_SEARCH_CALLS = clampInt(process.env.MAX_SEARCH_CALLS, 20, 0, 100);
const RATE_LIMIT_MS = clampInt(process.env.RATE_LIMIT_MS, 150, 0, 5000);
const DRY_RUN = process.argv.includes("--dry-run") || parseBool(process.env.DRY_RUN, false);

// Curated major Ethiopian & Amharic music YouTube channels (handles resolved via channels.list - 1 unit each)
const DEFAULT_CHANNEL_HANDLES = [
  "@HopeMusicEthiopia",
  "@NahomRecordsInc",
  "@MinewShewaTube",
  "@AdmasMusic",
  "@EthiopianMusic",
  "@MusicEthiopia",
  "@Yegna",
  "@AbolTVMusic",
  "@KanaMusicEthiopia",
  "@BilenMusic",
  "@ZemaTube",
  "@YaredMusic",
  "@AmharicOldies",
  "@EthioGospel",
  "@MezmurTube",
  "@MulugetaMezmur",
  "@AddisZema",
  "@EthioJazzClub",
  "@SodereMusic",
  "@DerejeMusic",
];

// Fallback search keywords (used ONLY if channel uploads fall short of TARGET_COUNT)
const FALLBACK_KEYWORDS = [
  "Amharic music",
  "Tizita",
  "Ethiopian gospel",
  "Amharic oldies",
  "Ethiopian traditional music",
  "Ethio jazz",
  "አዲስ የኢትዮጵያ ሙዚቃ",
  "አማርኛ መዝሙር",
];

// YouTube video category IDs -> friendly labels
const YT_CATEGORY_MAP = {
  "10": "Music",
  "24": "Entertainment",
  "22": "People & Blogs",
  "29": "Community",
  "1": "Film & Animation",
};

// Runtime metrics
const stats = {
  quotaUnitsEstimated: 0,
  channelsResolved: 0,
  channelsSkipped: 0,
  videosFetched: 0,
  videosEnriched: 0,
  videosSkipped: 0,
  duplicatesPrevented: 0,
  searchCallsUsed: 0,
  batchesCommitted: 0,
  docsWritten: 0,
  quotaExhausted: false,
};

const http = axios.create({
  baseURL: YOUTUBE_API_BASE,
  timeout: 15000,
  headers: {
    Accept: "application/json",
    "User-Agent": "MelodyYouTubeSeeder/1.0",
  },
});

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------
function clampInt(raw, fallback, min, max) {
  const parsed = Number.parseInt(String(raw ?? ""), 10);
  if (!Number.isFinite(parsed)) return fallback;
  return Math.min(Math.max(parsed, min), max);
}

function parseBool(raw, fallback) {
  if (raw === undefined || raw === null || raw === "") return fallback;
  return ["1", "true", "yes", "y"].includes(String(raw).trim().toLowerCase());
}

function sleep(ms) {
  if (ms <= 0) return Promise.resolve();
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function parseCsvEnv(raw) {
  if (!raw) return [];
  return raw
    .split(",")
    .map((entry) => entry.trim())
    .filter(Boolean);
}

function decodeHtmlEntities(input) {
  if (typeof input !== "string") return "";
  return input
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&#x27;/g, "'")
    .replace(/\s+/g, " ")
    .trim();
}

function isSafeHttpsUrl(url) {
  if (typeof url !== "string" || url.length === 0 || url.length > 500) return false;
  try {
    const parsed = new URL(url);
    return parsed.protocol === "https:";
  } catch {
    return false;
  }
}

function pickBestThumbnail(thumbnails, youtubeId) {
  const candidate =
    thumbnails?.maxres?.url ||
    thumbnails?.standard?.url ||
    thumbnails?.high?.url ||
    thumbnails?.medium?.url ||
    thumbnails?.default?.url ||
    `https://i.ytimg.com/vi/${youtubeId}/hqdefault.jpg`;
  return isSafeHttpsUrl(candidate)
    ? candidate
    : `https://i.ytimg.com/vi/${youtubeId}/hqdefault.jpg`;
}

function parseIsoDurationToMs(iso) {
  if (typeof iso !== "string") return 0;
  const match = iso.match(/^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/);
  if (!match) return 0;
  const hours = Number.parseInt(match[1] || "0", 10);
  const minutes = Number.parseInt(match[2] || "0", 10);
  const seconds = Number.parseInt(match[3] || "0", 10);
  return ((hours * 3600) + (minutes * 60) + seconds) * 1000;
}

function formatDurationMs(ms) {
  if (!Number.isFinite(ms) || ms <= 0) return "";
  const totalSeconds = Math.floor(ms / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  const pad = (n) => String(n).padStart(2, "0");
  return hours > 0 ? `${hours}:${pad(minutes)}:${pad(seconds)}` : `${minutes}:${pad(seconds)}`;
}

function inferCategory({ title, artist, tags, categoryId, fallbackHint }) {
  const haystack = `${title} ${artist} ${(tags || []).join(" ")} ${fallbackHint || ""}`.toLowerCase();
  if (haystack.includes("mezmur") || haystack.includes("gospel") || haystack.includes("መዝሙር")) {
    return "Ethiopian Gospel";
  }
  if (haystack.includes("tizita") || haystack.includes("ትዝታ")) {
    return "Tizita";
  }
  if (haystack.includes("oldie") || haystack.includes("classic") || haystack.includes("የድሮ") || haystack.includes("197") || haystack.includes("198") || haystack.includes("199")) {
    return "Amharic Oldies";
  }
  if (haystack.includes("eskista") || haystack.includes("እስክስታ") || haystack.includes("traditional")) {
    return "Eskista & Traditional";
  }
  if (haystack.includes("jazz") || haystack.includes("ethio-jazz") || haystack.includes("ethio jazz")) {
    return "Ethio-Jazz";
  }
  if (fallbackHint && fallbackHint.trim()) {
    return fallbackHint.trim().slice(0, 60);
  }
  return YT_CATEGORY_MAP[String(categoryId || "")] || "Amharic Music";
}

function normalizeTags(rawTags, fallbackCategory) {
  const unique = new Set();
  for (const tag of Array.isArray(rawTags) ? rawTags : []) {
    const cleaned = decodeHtmlEntities(String(tag)).slice(0, 60);
    if (cleaned.length >= 2) unique.add(cleaned);
    if (unique.size >= 20) break;
  }
  if (unique.size === 0 && fallbackCategory) {
    unique.add(fallbackCategory);
  }
  return Array.from(unique);
}

function isQuotaExceededError(err) {
  const status = err?.response?.status;
  const reasons = err?.response?.data?.error?.errors || [];
  return (
    (status === 403 || status === 429) &&
    reasons.some((e) => e.reason === "quotaExceeded" || e.reason === "dailyLimitExceeded")
  );
}

async function youtubeGet(endpoint, params, quotaCost = 1, maxRetries = 3) {
  if (stats.quotaExhausted) return null;

  for (let attempt = 1; attempt <= maxRetries; attempt++) {
    try {
      const response = await http.get(endpoint, {
        params: {
          ...params,
          key: YOUTUBE_API_KEY,
        },
      });
      stats.quotaUnitsEstimated += quotaCost;
      if (RATE_LIMIT_MS > 0) await sleep(RATE_LIMIT_MS);
      return response.data;
    } catch (err) {
      if (isQuotaExceededError(err)) {
        stats.quotaExhausted = true;
        console.error(
          `[QUOTA] YouTube API daily quota exceeded (estimated ${stats.quotaUnitsEstimated} units used). Flushing buffered writes and exiting cleanly.`
        );
        return null;
      }

      const status = err?.response?.status;
      const retryable = status === 429 || (status >= 500 && status <= 599) || !status;
      const message = err?.response?.data?.error?.message || err.message;

      if (retryable && attempt < maxRetries) {
        const delayMs = 600 * Math.pow(2, attempt - 1);
        console.warn(`[RETRY ${attempt}/${maxRetries}] ${endpoint} failed (${status || "network"}: ${message}). Waiting ${delayMs}ms...`);
        await sleep(delayMs);
        continue;
      }

      console.error(`[ERROR] ${endpoint} failed (${status || "network"}): ${message}`);
      return null;
    }
  }
  return null;
}

// ---------------------------------------------------------------------------
// Firebase Admin Initialization
// ---------------------------------------------------------------------------
function initFirestoreAdmin() {
  if (DRY_RUN) {
    console.log("[INIT] DRY_RUN enabled — Firestore writes are disabled.");
    return null;
  }

  const credPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
    ? path.resolve(process.env.GOOGLE_APPLICATION_CREDENTIALS)
    : null;

  let credential;
  if (credPath && fs.existsSync(credPath)) {
    const serviceAccount = JSON.parse(fs.readFileSync(credPath, "utf8"));
    credential = admin.credential.cert(serviceAccount);
    console.log(`[INIT] Loaded Firebase Admin credentials from ${path.basename(credPath)}.`);
  } else {
    // Supports Application Default Credentials (Cloud Run, GCE, gcloud auth application-default login)
    credential = admin.credential.applicationDefault();
    console.log("[INIT] Using Application Default Credentials for Firebase Admin.");
  }

  const app = admin.initializeApp({
    credential,
    projectId: FIREBASE_PROJECT_ID,
  });

  const db =
    FIREBASE_DATABASE_ID && FIREBASE_DATABASE_ID !== "(default)"
      ? getFirestore(app, FIREBASE_DATABASE_ID)
      : getFirestore(app);

  db.settings({ ignoreUndefinedProperties: true });
  console.log(`[INIT] Connected to Firestore database="${FIREBASE_DATABASE_ID}", collection="${SONGS_COLLECTION}".`);
  return db;
}

// ---------------------------------------------------------------------------
// YouTube Data API v3 Fetchers
// ---------------------------------------------------------------------------
async function resolveChannelUploads(identifier, mode) {
  const params = {
    part: "contentDetails,snippet",
    maxResults: 1,
  };
  if (mode === "id") {
    params.id = identifier;
  } else if (mode === "handle") {
    params.forHandle = identifier.startsWith("@") ? identifier : `@${identifier}`;
  } else {
    params.forUsername = identifier.replace(/^@/, "");
  }

  const data = await youtubeGet("/channels", params, 1);
  const item = data?.items?.[0];
  if (!item) return null;

  const uploadsPlaylistId = item?.contentDetails?.relatedPlaylists?.uploads;
  if (!uploadsPlaylistId) return null;

  return {
    channelId: item.id,
    channelTitle: decodeHtmlEntities(item.snippet?.title || identifier),
    uploadsPlaylistId,
  };
}

async function fetchChannelVideoBatch(channel, maxToCollect, seenIds) {
  const collected = [];
  let pageToken = undefined;
  let pageNum = 0;

  while (collected.length < maxToCollect && !stats.quotaExhausted) {
    const data = await youtubeGet(
      "/playlistItems",
      {
        part: "snippet,contentDetails",
        playlistId: channel.uploadsPlaylistId,
        maxResults: YOUTUBE_PAGE_SIZE,
        ...(pageToken ? { pageToken } : {}),
      },
      1
    );

    if (!data || !Array.isArray(data.items) || data.items.length === 0) break;
    pageNum += 1;

    for (const item of data.items) {
      const youtubeId = String(item?.contentDetails?.videoId || item?.snippet?.resourceId?.videoId || "").trim();
      const rawTitle = decodeHtmlEntities(item?.snippet?.title || "");

      if (!YOUTUBE_ID_PATTERN.test(youtubeId)) {
        stats.videosSkipped += 1;
        continue;
      }
      if (!rawTitle || rawTitle === "Deleted video" || rawTitle === "Private video") {
        stats.videosSkipped += 1;
        continue;
      }
      if (seenIds.has(youtubeId)) {
        stats.duplicatesPrevented += 1;
        continue;
      }

      seenIds.add(youtubeId);
      const artist = decodeHtmlEntities(item?.snippet?.videoOwnerChannelTitle || item?.snippet?.channelTitle || channel.channelTitle).slice(0, 140);
      const publishedAt = item?.contentDetails?.videoPublishedAt || item?.snippet?.publishedAt || new Date().toISOString();
      const thumbnail = pickBestThumbnail(item?.snippet?.thumbnails, youtubeId);

      collected.push({
        youtubeId,
        title: rawTitle.slice(0, 180),
        artist: artist || channel.channelTitle,
        thumbnail,
        publishedAt,
        categoryHint: "",
        tags: [],
        duration: "",
        durationMs: 0,
      });
      stats.videosFetched += 1;

      if (collected.length >= maxToCollect) break;
    }

    if (pageNum % 5 === 0) {
      console.log(`  [${channel.channelTitle}] page ${pageNum} -> ${collected.length} videos collected (quota ~${stats.quotaUnitsEstimated})`);
    }

    pageToken = data.nextPageToken;
    if (!pageToken) break;
  }

  return collected;
}

async function fetchFallbackSearchVideos(keyword, maxToCollect, seenIds) {
  const collected = [];
  let pageToken = undefined;

  while (collected.length < maxToCollect && stats.searchCallsUsed < MAX_SEARCH_CALLS && !stats.quotaExhausted) {
    stats.searchCallsUsed += 1;
    const data = await youtubeGet(
      "/search",
      {
        part: "snippet",
        type: "video",
        videoCategoryId: "10", // Music
        videoEmbeddable: "true",
        q: keyword,
        maxResults: YOUTUBE_PAGE_SIZE,
        ...(pageToken ? { pageToken } : {}),
      },
      100
    );

    if (!data || !Array.isArray(data.items) || data.items.length === 0) break;

    for (const item of data.items) {
      const youtubeId = String(item?.id?.videoId || "").trim();
      const rawTitle = decodeHtmlEntities(item?.snippet?.title || "");
      if (!YOUTUBE_ID_PATTERN.test(youtubeId) || !rawTitle) {
        stats.videosSkipped += 1;
        continue;
      }
      if (seenIds.has(youtubeId)) {
        stats.duplicatesPrevented += 1;
        continue;
      }
      seenIds.add(youtubeId);

      collected.push({
        youtubeId,
        title: rawTitle.slice(0, 180),
        artist: decodeHtmlEntities(item?.snippet?.channelTitle || "Ethiopian Artist").slice(0, 140),
        thumbnail: pickBestThumbnail(item?.snippet?.thumbnails, youtubeId),
        publishedAt: item?.snippet?.publishedAt || new Date().toISOString(),
        categoryHint: keyword,
        tags: [keyword],
        duration: "",
        durationMs: 0,
      });
      stats.videosFetched += 1;

      if (collected.length >= maxToCollect) break;
    }

    pageToken = data.nextPageToken;
    if (!pageToken) break;
  }

  return collected;
}

async function enrichVideosWithDetails(videos) {
  if (!INCLUDE_DURATION || videos.length === 0 || stats.quotaExhausted) return videos;

  const byId = new Map(videos.map((v) => [v.youtubeId, v]));

  for (let i = 0; i < videos.length && !stats.quotaExhausted; i += VIDEO_DETAILS_BATCH_SIZE) {
    const chunk = videos.slice(i, i + VIDEO_DETAILS_BATCH_SIZE);
    const ids = chunk.map((v) => v.youtubeId).join(",");

    const data = await youtubeGet(
      "/videos",
      {
        part: "contentDetails,snippet,status",
        id: ids,
        maxResults: VIDEO_DETAILS_BATCH_SIZE,
      },
      1
    );

    if (!data || !Array.isArray(data.items)) continue;

    for (const item of data.items) {
      const target = byId.get(item.id);
      if (!target) continue;

      if (item.status?.embeddable === false || item.status?.privacyStatus === "private") {
        target.skip = true;
        stats.videosSkipped += 1;
        continue;
      }

      const isoDuration = item.contentDetails?.duration || "";
      const durationMs = parseIsoDurationToMs(isoDuration);
      target.durationMs = durationMs;
      target.duration = formatDurationMs(durationMs) || isoDuration;
      target.durationIso = isoDuration;
      target.categoryId = item.snippet?.categoryId || "";
      target.tags = item.snippet?.tags || target.tags || [];
      if (item.snippet?.thumbnails) {
        target.thumbnail = pickBestThumbnail(item.snippet.thumbnails, target.youtubeId);
      }
      stats.videosEnriched += 1;
    }
  }

  return videos.filter((v) => !v.skip);
}

// ---------------------------------------------------------------------------
// Firestore Batch Writer (max 500 documents per commit)
// ---------------------------------------------------------------------------
async function commitBatchToFirestore(db, records) {
  if (records.length === 0) return;

  if (DRY_RUN) {
    stats.batchesCommitted += 1;
    stats.docsWritten += records.length;
    console.log(`[DRY-RUN] Would write batch #${stats.batchesCommitted} (${records.length} docs). Sample:`, {
      youtubeId: records[0].youtubeId,
      title: records[0].title,
      artist: records[0].artist,
      duration: records[0].duration,
      category: records[0].category,
      thumbnail: records[0].thumbnail,
    });
    return;
  }

  const maxRetries = 3;
  for (let attempt = 1; attempt <= maxRetries; attempt++) {
    try {
      const batch = db.batch();
      const collectionRef = db.collection(SONGS_COLLECTION);

      for (const record of records) {
        const docRef = collectionRef.doc(record.youtubeId);
        batch.set(
          docRef,
          {
            youtubeId: record.youtubeId,
            title: record.title,
            artist: record.artist,
            thumbnail: record.thumbnail,
            duration: record.duration,
            durationMs: record.durationMs,
            category: record.category,
            tags: record.tags,
            publishedAt: record.publishedAt,
            addedAt: FieldValue.serverTimestamp(),
            source: "youtube",
            visibility: "public",
          },
          { merge: true }
        );
      }

      await batch.commit();
      stats.batchesCommitted += 1;
      stats.docsWritten += records.length;
      console.log(
        `[FIRESTORE] Committed batch #${stats.batchesCommitted} (${records.length} docs) | Total written: ${stats.docsWritten}/${TARGET_COUNT}`
      );
      return;
    } catch (err) {
      if (attempt < maxRetries) {
        const delayMs = 1000 * Math.pow(2, attempt - 1);
        console.warn(`[FIRESTORE RETRY ${attempt}/${maxRetries}] ${err.message}. Waiting ${delayMs}ms...`);
        await sleep(delayMs);
        continue;
      }
      throw err;
    }
  }
}

function finalizeRecord(raw) {
  const category = inferCategory({
    title: raw.title,
    artist: raw.artist,
    tags: raw.tags,
    categoryId: raw.categoryId,
    fallbackHint: raw.categoryHint,
  });
  return {
    youtubeId: raw.youtubeId,
    title: raw.title,
    artist: raw.artist,
    thumbnail: raw.thumbnail,
    duration: raw.duration || "",
    durationMs: Number.isFinite(raw.durationMs) ? Math.max(0, Math.floor(raw.durationMs)) : 0,
    category,
    tags: normalizeTags(raw.tags, category),
    publishedAt: raw.publishedAt,
  };
}

// ---------------------------------------------------------------------------
// Main Execution Pipeline
// ---------------------------------------------------------------------------
async function main() {
  if (!YOUTUBE_API_KEY) {
    console.error("[FATAL] YOUTUBE_API_KEY is missing. Copy .env.example to .env and set your YouTube Data API v3 key.");
    process.exit(1);
  }

  const db = initFirestoreAdmin();
  const seenIds = new Set();
  const writeBuffer = [];

  const envHandles = parseCsvEnv(process.env.CHANNEL_HANDLES);
  const envIds = parseCsvEnv(process.env.CHANNEL_IDS);
  const handlesToResolve = envHandles.length > 0 ? envHandles : DEFAULT_CHANNEL_HANDLES;

  console.log("=================================================================");
  console.log(" Melody YouTube -> Firestore Seeder");
  console.log(` Target: ${TARGET_COUNT} | Collection: ${SONGS_COLLECTION} | Dry Run: ${DRY_RUN}`);
  console.log(` Channels: ${envIds.length} IDs + ${handlesToResolve.length} handles | Fallback Search: ${ENABLE_FALLBACK_SEARCH} (max ${MAX_SEARCH_CALLS})`);
  console.log("=================================================================");

  async function enqueueAndFlush(rawVideos) {
    const enriched = await enrichVideosWithDetails(rawVideos);
    for (const raw of enriched) {
      writeBuffer.push(finalizeRecord(raw));
      if (writeBuffer.length >= FIRESTORE_BATCH_LIMIT) {
        const chunk = writeBuffer.splice(0, FIRESTORE_BATCH_LIMIT);
        await commitBatchToFirestore(db, chunk);
      }
    }
  }

  // Phase 1: Explicit channel IDs (if provided) + curated handles via channels.list (1 unit each)
  const resolvedChannels = [];

  for (const id of envIds) {
    if (stats.quotaExhausted) break;
    const ch = await resolveChannelUploads(id, "id");
    if (ch) {
      resolvedChannels.push(ch);
      stats.channelsResolved += 1;
      console.log(`[CHANNEL] Resolved ID ${id} -> "${ch.channelTitle}" (uploads: ${ch.uploadsPlaylistId})`);
    } else {
      stats.channelsSkipped += 1;
      console.warn(`[CHANNEL] Could not resolve ID ${id}, skipping.`);
    }
  }

  for (const handle of handlesToResolve) {
    if (stats.quotaExhausted) break;
    const ch =
      (await resolveChannelUploads(handle, "handle")) ||
      (await resolveChannelUploads(handle, "username"));
    if (ch) {
      if (!resolvedChannels.some((existing) => existing.channelId === ch.channelId)) {
        resolvedChannels.push(ch);
        stats.channelsResolved += 1;
        console.log(`[CHANNEL] Resolved ${handle} -> "${ch.channelTitle}" (uploads: ${ch.uploadsPlaylistId})`);
      }
    } else {
      stats.channelsSkipped += 1;
      console.warn(`[CHANNEL] Could not resolve ${handle}, skipping.`);
    }
  }

  // Phase 2: Pull videos from each channel's Uploads playlist (1 quota unit / 50 videos)
  for (const channel of resolvedChannels) {
    if (seenIds.size >= TARGET_COUNT || stats.quotaExhausted) break;
    const remaining = TARGET_COUNT - seenIds.size;
    console.log(`\n[FETCH] Pulling uploads from "${channel.channelTitle}" (need up to ${remaining} more)...`);
    const videos = await fetchChannelVideoBatch(channel, remaining, seenIds);
    console.log(`[FETCH] "${channel.channelTitle}" returned ${videos.length} unique videos.`);
    await enqueueAndFlush(videos);
  }

  // Phase 3: Fallback keyword search ONLY if uploads did not reach TARGET_COUNT
  if (ENABLE_FALLBACK_SEARCH && seenIds.size < TARGET_COUNT && !stats.quotaExhausted) {
    console.log(`\n[FALLBACK] Reached ${seenIds.size}/${TARGET_COUNT} from channels. Running capped keyword fallback (max ${MAX_SEARCH_CALLS} search calls)...`);
    for (const keyword of FALLBACK_KEYWORDS) {
      if (seenIds.size >= TARGET_COUNT || stats.searchCallsUsed >= MAX_SEARCH_CALLS || stats.quotaExhausted) {
        break;
      }
      const remaining = TARGET_COUNT - seenIds.size;
      console.log(`[FALLBACK] Searching "${keyword}" (need up to ${remaining} more)...`);
      const videos = await fetchFallbackSearchVideos(keyword, remaining, seenIds);
      console.log(`[FALLBACK] "${keyword}" yielded ${videos.length} new unique videos.`);
      await enqueueAndFlush(videos);
    }
  }

  // Flush any remaining documents (< 500)
  if (writeBuffer.length > 0) {
    await commitBatchToFirestore(db, writeBuffer.splice(0, writeBuffer.length));
  }

  console.log("\n=================================================================");
  console.log(" Seed Summary");
  console.log("-----------------------------------------------------------------");
  console.log(` Channels resolved       : ${stats.channelsResolved} (skipped: ${stats.channelsSkipped})`);
  console.log(` Unique videos fetched   : ${stats.videosFetched}`);
  console.log(` Videos enriched (50/req): ${stats.videosEnriched}`);
  console.log(` Skipped / filtered      : ${stats.videosSkipped}`);
  console.log(` Duplicates prevented    : ${stats.duplicatesPrevented}`);
  console.log(` Fallback search calls   : ${stats.searchCallsUsed}/${MAX_SEARCH_CALLS}`);
  console.log(` Firestore batches       : ${stats.batchesCommitted}`);
  console.log(` Documents written       : ${stats.docsWritten}`);
  console.log(` Estimated API quota used: ~${stats.quotaUnitsEstimated} units`);
  if (stats.quotaExhausted) {
    console.log(" Note: Stopped early due to daily YouTube quota limit. Re-run tomorrow to continue (duplicates are skipped automatically).");
  }
  console.log("=================================================================");
}

main().catch((err) => {
  console.error("[FATAL]", err?.message || err);
  process.exit(1);
});
