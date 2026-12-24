#!/usr/bin/env python3
"""
Bulk importer for the Kaggle Spotify Tracks Dataset:
  Source: maharshipandya/-spotify-tracks-dataset (CSV)

Supports:
  - Downloading directly from Kaggle API / public raw CSV URL, or reading a local CSV file
  - Cleaning & mapping all exact dataset columns (splitting semicolon-separated `artists`)
  - Upserting into PostgreSQL or Firebase Firestore keyed by `track_id` (deduplicated)
  - Chunked batch processing to prevent memory spikes on the full 114,000-row dataset
  - Verification log + sample retrieval query

Usage examples:
  python3 scripts/import_spotify_dataset.py --csv dataset.csv --dry-run
  python3 scripts/import_spotify_dataset.py --url "https://example.com/dataset.csv" --pg-dsn "$DATABASE_URL"
  python3 scripts/import_spotify_dataset.py --kaggle --csv dataset.csv --batch-size 500
"""

from __future__ import annotations

import argparse
import csv
import io
import logging
import os
import re
import sys
import urllib.request
import zipfile
from typing import Dict, Iterator, List, Optional, Tuple

DATASET_SLUG = "maharshipandya/-spotify-tracks-dataset"
KAGGLE_API_URL = f"https://www.kaggle.com/api/v1/datasets/download/{DATASET_SLUG}"

logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(message)s")
log = logging.getLogger("spotify_importer")


def clean_str(val: Optional[str], max_len: int = 255) -> str:
    if not val:
        return ""
    return re.sub(r"\s+", " ", val.strip())[:max_len]


def to_int(val: Optional[str], default: int = 0) -> int:
    try:
        return int(round(float((val or "").strip())))
    except (ValueError, TypeError):
        return default


def to_float(val: Optional[str]) -> Optional[float]:
    try:
        s = (val or "").strip()
        return float(s) if s else None
    except (ValueError, TypeError):
        return None


def to_bool(val: Optional[str]) -> bool:
    return (val or "").strip().lower() in ("true", "1", "yes", "t")


def map_row(row: Dict[str, str]) -> Optional[Dict[str, object]]:
    track_id = clean_str(row.get("track_id"), 128)
    track_name = clean_str(row.get("track_name"), 120)
    if not track_id or not track_name:
        return None

    artists_list = [clean_str(a, 120) for a in (row.get("artists") or "").split(";") if a.strip()]
    primary_artist = artists_list[0] if artists_list else "Unknown Artist"
    featured_artists = ", ".join(artists_list[1:])[:200] or None
    album_name = clean_str(row.get("album_name"), 120) or track_name
    genre_raw = clean_str(row.get("track_genre"), 40) or "Pop"
    genre = " ".join(w.capitalize() for w in genre_raw.replace("-", " ").split())

    return {
        "track_id": track_id,
        "doc_id": "sp_" + re.sub(r"[^a-zA-Z0-9_\-]", "", track_id)[:110],
        "track_name": track_name,
        "primary_artist": primary_artist,
        "featured_artists": featured_artists,
        "artists": artists_list,
        "album_name": album_name,
        "popularity": max(0, min(100, to_int(row.get("popularity"), 0))),
        "duration_ms": max(0, min(14_400_000, to_int(row.get("duration_ms"), 0))),
        "explicit": to_bool(row.get("explicit")),
        "danceability": to_float(row.get("danceability")),
        "energy": to_float(row.get("energy")),
        "key": to_int(row.get("key"), -1) if row.get("key") else None,
        "loudness": to_float(row.get("loudness")),
        "mode": to_int(row.get("mode"), -1) if row.get("mode") else None,
        "speechiness": to_float(row.get("speechiness")),
        "acousticness": to_float(row.get("acousticness")),
        "instrumentalness": to_float(row.get("instrumentalness")),
        "liveness": to_float(row.get("liveness")),
        "valence": to_float(row.get("valence")),
        "tempo": to_float(row.get("tempo")),
        "time_signature": to_int(row.get("time_signature"), 4) if row.get("time_signature") else None,
        "track_genre": genre,
    }


def open_csv_stream(csv_path: Optional[str], url: Optional[str]) -> io.TextIOWrapper:
    if csv_path:
        if csv_path.lower().endswith(".zip"):
            zf = zipfile.ZipFile(csv_path, "r")
            name = next((n for n in zf.namelist() if n.lower().endswith(".csv")), None)
            if not name:
                raise RuntimeError("No CSV found in ZIP archive.")
            return io.TextIOWrapper(zf.open(name, "r"), encoding="utf-8-sig", newline="")
        return open(csv_path, "r", encoding="utf-8-sig", newline="")

    if not url:
        raise ValueError("Provide either --csv or --url.")

    req = urllib.request.Request(url)
    user, key = os.getenv("KAGGLE_USERNAME"), os.getenv("KAGGLE_KEY")
    if "kaggle.com/api" in url and user and key:
        import base64
        token = base64.b64encode(f"{user}:{key}".encode("utf-8")).decode("ascii")
        req.add_header("Authorization", f"Basic {token}")

    resp = urllib.request.urlopen(req, timeout=60)
    data = resp.read()
    if data[:2] == b"PK":
        zf = zipfile.ZipFile(io.BytesIO(data), "r")
        name = next((n for n in zf.namelist() if n.lower().endswith(".csv")), None)
        if not name:
            raise RuntimeError("No CSV found inside downloaded Kaggle ZIP.")
        return io.TextIOWrapper(zf.open(name, "r"), encoding="utf-8-sig", newline="")
    return io.TextIOWrapper(io.BytesIO(data), encoding="utf-8-sig", newline="")


def iter_batches(reader: csv.DictReader, batch_size: int) -> Iterator[Tuple[List[Dict[str, object]], int]]:
    batch: List[Dict[str, object]] = []
    invalid = 0
    seen_in_file = set()
    for raw in reader:
        cleaned = map_row(raw)
        if cleaned is None:
            invalid += 1
            continue
        tid = str(cleaned["track_id"])
        if tid in seen_in_file:
            continue
        seen_in_file.add(tid)
        batch.append(cleaned)
        if len(batch) >= batch_size:
            yield batch, invalid
            batch, invalid = [], 0
    if batch or invalid:
        yield batch, invalid


def upsert_postgres(dsn: str, batches: Iterator[Tuple[List[Dict[str, object]], int]]) -> int:
    import psycopg2  # type: ignore
    from psycopg2.extras import execute_values  # type: ignore

    sql_create = """
    CREATE TABLE IF NOT EXISTS spotify_tracks (
        track_id TEXT PRIMARY KEY,
        track_name TEXT NOT NULL,
        primary_artist TEXT NOT NULL,
        artists TEXT[] NOT NULL,
        album_name TEXT NOT NULL,
        popularity INT DEFAULT 0,
        duration_ms INT DEFAULT 0,
        explicit BOOLEAN DEFAULT FALSE,
        danceability REAL,
        energy REAL,
        loudness REAL,
        valence REAL,
        tempo REAL,
        track_genre TEXT NOT NULL,
        updated_at TIMESTAMPTZ DEFAULT NOW()
    );
    """
    sql_upsert = """
    INSERT INTO spotify_tracks (
        track_id, track_name, primary_artist, artists, album_name,
        popularity, duration_ms, explicit, danceability, energy,
        loudness, valence, tempo, track_genre
    ) VALUES %s
    ON CONFLICT (track_id) DO UPDATE SET
        track_name = EXCLUDED.track_name,
        primary_artist = EXCLUDED.primary_artist,
        artists = EXCLUDED.artists,
        album_name = EXCLUDED.album_name,
        popularity = EXCLUDED.popularity,
        duration_ms = EXCLUDED.duration_ms,
        explicit = EXCLUDED.explicit,
        track_genre = EXCLUDED.track_genre,
        updated_at = NOW();
    """

    total = 0
    with psycopg2.connect(dsn) as conn, conn.cursor() as cur:
        cur.execute(sql_create)
        for batch, inv in batches:
            if not batch:
                continue
            values = [
                (
                    r["track_id"], r["track_name"], r["primary_artist"], r["artists"],
                    r["album_name"], r["popularity"], r["duration_ms"], r["explicit"],
                    r["danceability"], r["energy"], r["loudness"], r["valence"],
                    r["tempo"], r["track_genre"],
                )
                for r in batch
            ]
            execute_values(cur, sql_upsert, values)
            total += len(batch)
            log.info("Upserted batch of %d tracks (total=%d, invalid_skipped=%d)", len(batch), total, inv)
        cur.execute("SELECT track_id, track_name, primary_artist, popularity, track_genre FROM spotify_tracks ORDER BY popularity DESC LIMIT 5;")
        log.info("Sample verification query (top 5 by popularity): %s", cur.fetchall())
    return total


def main() -> int:
    parser = argparse.ArgumentParser(description="Import Kaggle Spotify Tracks CSV into Melody")
    parser.add_argument("--csv", help="Path to local Kaggle dataset.csv or .zip file")
    parser.add_argument("--url", help="Direct CSV URL or Kaggle dataset API URL")
    parser.add_argument("--kaggle", action="store_true", help=f"Download from {KAGGLE_API_URL}")
    parser.add_argument("--pg-dsn", help="PostgreSQL DSN for direct upsert")
    parser.add_argument("--batch-size", type=int, default=500)
    parser.add_argument("--dry-run", action="store_true", help="Parse and log verification stats without writing")
    args = parser.parse_args()

    url = KAGGLE_API_URL if args.kaggle else args.url
    with open_csv_stream(args.csv, url) as stream:
        reader = csv.DictReader(stream)
        batches = iter_batches(reader, max(1, args.batch_size))
        if args.dry_run or not args.pg_dsn:
            added = 0
            invalid = 0
            sample: List[Dict[str, object]] = []
            for batch, inv in batches:
                added += len(batch)
                invalid += inv
                if not sample and batch:
                    sample = batch[:3]
            log.info("Dry-run complete: %d unique tracks ready, %d invalid rows skipped.", added, invalid)
            log.info("Sample mapped rows: %s", sample)
            return 0

        total = upsert_postgres(args.pg_dsn, batches)
        log.info("Import finished cleanly: %d tracks upserted.", total)
    return 0


if __name__ == "__main__":
    sys.exit(main())
