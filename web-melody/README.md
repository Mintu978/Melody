# Melody Web (Zero-Click Auto-Seeding Edition)

Spotify-style Ethiopian/Amharic music streaming web app built with React, Vite, Tailwind CSS, Firebase Firestore, and the YouTube IFrame Player API.

## Setup

1. Copy `.env.example` to `.env` and fill in your keys:
   - `VITE_YOUTUBE_API_KEY`
   - `VITE_FIREBASE_API_KEY`
   - `VITE_FIREBASE_AUTH_DOMAIN`
   - `VITE_FIREBASE_PROJECT_ID`
   - `VITE_FIREBASE_STORAGE_BUCKET`
   - `VITE_FIREBASE_MESSAGING_SENDER_ID`
   - `VITE_FIREBASE_APP_ID`
   - `VITE_FIREBASE_DATABASE_ID` (optional)
2. Install & run:
   ```bash
   npm install
   npm run dev
   ```

## How Zero-Click Auto-Seeding Works

- On startup (`App.jsx`), `runAutoSeeder()` checks Firestore `songs` count and `system/seederState` (with `localStorage` fallback).
- Uses only `channels.list` and `playlistItems.list` (1 quota unit per 50 videos — never `search.list`).
- Saves batches of up to 500 songs using `youtubeId` as the Firestore Document ID.
- Resumes automatically across page reloads until 10,000 songs are synced, showing a subtle corner pill (`Syncing library: X / 10,000`) that auto-hides when complete.
