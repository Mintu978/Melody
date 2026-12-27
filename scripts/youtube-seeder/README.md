# Melody YouTube-to-Firestore Seeder

Seeds up to **10,000** Amharic & Ethiopian music videos from YouTube into Firestore (`songs/{youtubeId}`) using **quota-efficient** API endpoints.

## Quota Efficiency
- `channels.list` (`1` unit) resolves each channel's hidden **Uploads** playlist ID.
- `playlistItems.list` (`1` unit per `50` videos) paginates uploads instead of `search.list` (`100` units).
  - Fetching `10,000` videos from channel uploads takes **~200 units** instead of **20,000+ units**.
- `videos.list` (`1` unit per `50` videos) optionally enriches duration, tags, and embeddability.
- Fallback keyword search (`Amharic music`, `Tizita`, `Ethiopian gospel`, `Amharic oldies`) only runs if uploads fall short and is capped by `MAX_SEARCH_CALLS`.

## Setup
```bash
cd scripts/youtube-seeder
npm install
cp .env.example .env
```

Fill in `.env`:
- `YOUTUBE_API_KEY`: YouTube Data API v3 key from Google Cloud Console.
- `GOOGLE_APPLICATION_CREDENTIALS`: Path to your Firebase service account JSON (never commit this file).
- `FIREBASE_DATABASE_ID`: Defaults to Melody's named database (`ai-studio-android-melody-38301cc5-1edc-4f40-96fc-f9842074953a`). Change to `(default)` if using a standard Firebase project.

## Run
```bash
# Dry run (validates API key, resolves channels, prints sample doc, no Firestore writes)
npm run seed:dry

# Full seed (writes in 500-document Firestore batches, idempotent by youtubeId)
npm run seed
```

## Files
- `seedDatabase.js` — Node.js seeder (`firebase-admin` + `axios` + `dotenv`)
- `package.json` — Exact dependencies and scripts
- `.env.example` — Environment configuration template
- `firestore.songs.rules` — Standalone rules snippet (public read, admin-only write; also merged into `/firestore.rules`)
- `YouTubeAudioPlayer.jsx` — React snippet using the YouTube IFrame Player API as an audio-focused player
