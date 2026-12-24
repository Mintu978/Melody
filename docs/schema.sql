-- Melody PostgreSQL Schema Migration (Reference Relational Backend Architecture)
-- Matches the live Android app's Firestore data model and adds server-side HLS/variant tables.

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE IF NOT EXISTS users (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  firebase_uid TEXT UNIQUE NOT NULL,
  display_name VARCHAR(80) NOT NULL,
  email VARCHAR(200),
  bio VARCHAR(400),
  avatar_url TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS albums (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  title VARCHAR(120) NOT NULL,
  cover_url TEXT,
  release_date DATE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS tracks (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  album_id UUID REFERENCES albums(id) ON DELETE SET NULL,
  title VARCHAR(120) NOT NULL,
  artist VARCHAR(120) NOT NULL,
  featured_artists VARCHAR(200),
  release_type VARCHAR(16) NOT NULL CHECK (release_type IN ('Single', 'Album')),
  genre VARCHAR(40) NOT NULL,
  language VARCHAR(24) NOT NULL CHECK (language IN ('Amharic', 'English', 'Bilingual')),
  visibility VARCHAR(16) NOT NULL CHECK (visibility IN ('public', 'unlisted', 'private')) DEFAULT 'public',
  status VARCHAR(16) NOT NULL CHECK (status IN ('processing', 'live', 'rejected')) DEFAULT 'processing',
  explicit BOOLEAN NOT NULL DEFAULT FALSE,
  duration_ms INTEGER NOT NULL CHECK (duration_ms >= 0),
  bpm INTEGER CHECK (bpm BETWEEN 40 AND 240),
  cover_url TEXT,
  raw_audio_url TEXT NOT NULL,
  play_count BIGINT NOT NULL DEFAULT 0,
  likes_count BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS track_audio_variants (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  track_id UUID NOT NULL REFERENCES tracks(id) ON DELETE CASCADE,
  variant_type VARCHAR(24) NOT NULL CHECK (variant_type IN ('original', 'enhanced', 'hls_128', 'hls_320', 'lossless')),
  storage_url TEXT NOT NULL,
  lufs_integrated NUMERIC(5,2),
  codec VARCHAR(32) NOT NULL,
  bitrate_kbps INTEGER,
  sha256_hash CHAR(64) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS track_lyrics_sync (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  track_id UUID NOT NULL REFERENCES tracks(id) ON DELETE CASCADE,
  language VARCHAR(32) NOT NULL,
  format VARCHAR(16) NOT NULL CHECK (format IN ('lrc', 'json_words')),
  cues_json JSONB NOT NULL,
  offset_ms INTEGER NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS playlists (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  name VARCHAR(100) NOT NULL,
  description VARCHAR(300),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS playlist_tracks (
  playlist_id UUID NOT NULL REFERENCES playlists(id) ON DELETE CASCADE,
  track_id UUID NOT NULL REFERENCES tracks(id) ON DELETE CASCADE,
  position INTEGER NOT NULL,
  added_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (playlist_id, track_id)
);

CREATE TABLE IF NOT EXISTS likes (
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  track_id UUID NOT NULL REFERENCES tracks(id) ON DELETE CASCADE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (user_id, track_id)
);

CREATE TABLE IF NOT EXISTS follows (
  follower_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  artist_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (follower_id, artist_id)
);

CREATE TABLE IF NOT EXISTS comments (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  track_id UUID NOT NULL REFERENCES tracks(id) ON DELETE CASCADE,
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  body VARCHAR(1000) NOT NULL,
  timestamp_ms INTEGER,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS ai_lyrics_drafts (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  title VARCHAR(120) NOT NULL,
  language VARCHAR(24) NOT NULL,
  genre VARCHAR(60) NOT NULL,
  mood VARCHAR(60) NOT NULL,
  bpm INTEGER NOT NULL,
  topic VARCHAR(500) NOT NULL,
  lyrics_geez TEXT,
  lyrics_romanized TEXT,
  lyrics_english TEXT,
  lrc_cues TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS listening_history (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  track_id UUID NOT NULL REFERENCES tracks(id) ON DELETE CASCADE,
  played_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS app_releases (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  commit_sha VARCHAR(40) NOT NULL UNIQUE,
  version_name VARCHAR(32) NOT NULL,
  version_code INTEGER NOT NULL UNIQUE,
  channel VARCHAR(16) NOT NULL CHECK (channel IN ('stable', 'beta')),
  build_status VARCHAR(16) NOT NULL CHECK (build_status IN ('success', 'failed')),
  apk_url TEXT NOT NULL,
  patch_url TEXT,
  patch_size_bytes BIGINT NOT NULL,
  sha256_hash CHAR(64) NOT NULL,
  release_notes TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS device_update_states (
  device_id VARCHAR(128) PRIMARY KEY,
  user_id UUID REFERENCES users(id) ON DELETE SET NULL,
  installed_commit_sha VARCHAR(40) NOT NULL,
  last_synced_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  network_policy VARCHAR(24) NOT NULL CHECK (network_policy IN ('wifi_only', 'metered_patch_ok')) DEFAULT 'metered_patch_ok'
);

CREATE INDEX IF NOT EXISTS idx_tracks_visibility_status ON tracks(visibility, status);
CREATE INDEX IF NOT EXISTS idx_tracks_genre ON tracks(genre);
CREATE INDEX IF NOT EXISTS idx_variants_track_id ON track_audio_variants(track_id);
CREATE INDEX IF NOT EXISTS idx_lyrics_track_id ON track_lyrics_sync(track_id);
CREATE INDEX IF NOT EXISTS idx_comments_track_time ON comments(track_id, timestamp_ms);
CREATE INDEX IF NOT EXISTS idx_history_user_time ON listening_history(user_id, played_at DESC);
CREATE INDEX IF NOT EXISTS idx_releases_channel_status ON app_releases(channel, build_status, version_code DESC);
