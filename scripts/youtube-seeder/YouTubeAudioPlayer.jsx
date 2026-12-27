import React, { useEffect, useRef, useState, useCallback } from "react";
import { initializeApp, getApps } from "firebase/app";
import {
  getFirestore,
  collection,
  query,
  orderBy,
  limit,
  getDocs,
} from "firebase/firestore";

/**
 * Firebase Web initialization (supply values via your bundler's env vars).
 * Uses the named Melody Firestore database when VITE_FIREBASE_DATABASE_ID is set.
 */
const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
};

const app = getApps().length ? getApps()[0] : initializeApp(firebaseConfig);
const databaseId = import.meta.env.VITE_FIREBASE_DATABASE_ID || "(default)";
const db = databaseId !== "(default)" ? getFirestore(app, databaseId) : getFirestore(app);

const YOUTUBE_ID_REGEX = /^[a-zA-Z0-9_-]{6,20}$/;

function isSafeHttpsUrl(url) {
  if (typeof url !== "string") return false;
  try {
    return new URL(url).protocol === "https:";
  } catch {
    return false;
  }
}

function formatSeconds(sec) {
  if (!Number.isFinite(sec) || sec <= 0) return "0:00";
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m}:${String(s).padStart(2, "0")}`;
}

/**
 * Audio-focused React player that reads Amharic tracks from the Firestore `songs`
 * collection and plays them via the official YouTube IFrame Player API.
 */
export default function YouTubeAudioPlayer({ pageSize = 25 }) {
  const [songs, setSongs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [currentIndex, setCurrentIndex] = useState(0);
  const [isPlaying, setIsPlaying] = useState(false);
  const [showVideoPreview, setShowVideoPreview] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [volume, setVolume] = useState(85);
  const [playerReady, setPlayerReady] = useState(false);

  const playerRef = useRef(null);
  const iframeHostRef = useRef(null);
  const progressTimerRef = useRef(null);

  const currentSong = songs[currentIndex] || null;

  // 1. Fetch public songs catalog from Firestore
  useEffect(() => {
    let active = true;
    async function loadSongs() {
      try {
        const q = query(
          collection(db, "songs"),
          orderBy("publishedAt", "desc"),
          limit(pageSize)
        );
        const snapshot = await getDocs(q);
        if (!active) return;
        const rows = snapshot.docs
          .map((doc) => ({ id: doc.id, ...doc.data() }))
          .filter((row) => YOUTUBE_ID_REGEX.test(row.youtubeId || row.id));
        setSongs(rows);
        setLoading(false);
      } catch (err) {
        if (!active) return;
        setError(err?.message || "Failed to load songs from Firestore.");
        setLoading(false);
      }
    }
    loadSongs();
    return () => {
      active = false;
    };
  }, [pageSize]);

  // 2. Load YouTube IFrame API script once
  useEffect(() => {
    if (window.YT?.Player) {
      setPlayerReady(true);
      return;
    }

    const previousCallback = window.onYouTubeIframeAPIReady;
    window.onYouTubeIframeAPIReady = () => {
      if (typeof previousCallback === "function") previousCallback();
      setPlayerReady(true);
    };

    if (!document.getElementById("youtube-iframe-api")) {
      const script = document.createElement("script");
      script.id = "youtube-iframe-api";
      script.src = "https://www.youtube.com/iframe_api";
      script.async = true;
      document.body.appendChild(script);
    }
  }, []);

  const handleNext = useCallback(() => {
    setCurrentIndex((prev) => (songs.length ? (prev + 1) % songs.length : 0));
  }, [songs.length]);

  const handlePrev = useCallback(() => {
    setCurrentIndex((prev) => (songs.length ? (prev - 1 + songs.length) % songs.length : 0));
  }, [songs.length]);

  // 3. Create or update the YT.Player instance when ready
  useEffect(() => {
    if (!playerReady || !currentSong || !iframeHostRef.current) return;
    const videoId = currentSong.youtubeId || currentSong.id;
    if (!YOUTUBE_ID_REGEX.test(videoId)) return;

    if (!playerRef.current) {
      playerRef.current = new window.YT.Player(iframeHostRef.current, {
        height: "112",
        width: "200",
        videoId,
        playerVars: {
          autoplay: 0,
          controls: 0,
          rel: 0,
          modestbranding: 1,
          playsinline: 1,
        },
        events: {
          onReady: (event) => {
            event.target.setVolume(volume);
            setDuration(event.target.getDuration() || 0);
          },
          onStateChange: (event) => {
            const state = event.data;
            if (state === window.YT.PlayerState.PLAYING) {
              setIsPlaying(true);
              setDuration(event.target.getDuration() || 0);
            } else if (state === window.YT.PlayerState.PAUSED) {
              setIsPlaying(false);
            } else if (state === window.YT.PlayerState.ENDED) {
              setIsPlaying(false);
              handleNext();
            }
          },
        },
      });
    } else if (typeof playerRef.current.loadVideoById === "function") {
      playerRef.current.loadVideoById(videoId);
      setCurrentTime(0);
    }
  }, [playerReady, currentSong, volume, handleNext]);

  // 4. Poll playback progress while playing
  useEffect(() => {
    clearInterval(progressTimerRef.current);
    if (isPlaying && playerRef.current) {
      progressTimerRef.current = setInterval(() => {
        const time = playerRef.current?.getCurrentTime?.() || 0;
        const total = playerRef.current?.getDuration?.() || 0;
        setCurrentTime(time);
        if (total > 0) setDuration(total);
      }, 500);
    }
    return () => clearInterval(progressTimerRef.current);
  }, [isPlaying]);

  // 5. Cleanup on unmount
  useEffect(() => {
    return () => {
      clearInterval(progressTimerRef.current);
      playerRef.current?.destroy?.();
      playerRef.current = null;
    };
  }, []);

  const togglePlay = () => {
    const player = playerRef.current;
    if (!player) return;
    if (isPlaying) player.pauseVideo();
    else player.playVideo();
  };

  const handleSeek = (event) => {
    const targetSec = Number(event.target.value);
    setCurrentTime(targetSec);
    playerRef.current?.seekTo?.(targetSec, true);
  };

  const handleVolume = (event) => {
    const nextVol = Number(event.target.value);
    setVolume(nextVol);
    playerRef.current?.setVolume?.(nextVol);
  };

  if (loading) return <div style={{ padding: 16 }}>Loading Amharic catalog…</div>;
  if (error) return <div style={{ padding: 16, color: "#E51D2E" }}>{error}</div>;
  if (!songs.length) return <div style={{ padding: 16 }}>No songs found in Firestore yet.</div>;

  const thumbnailUrl = isSafeHttpsUrl(currentSong?.thumbnail)
    ? currentSong.thumbnail
    : `https://i.ytimg.com/vi/${currentSong.youtubeId}/hqdefault.jpg`;

  return (
    <div style={{ maxWidth: 460, margin: "0 auto", fontFamily: "system-ui, sans-serif", color: "#17181E" }}>
      {/* Audio-focused Now Playing Card */}
      <div
        style={{
          background: "#FFFFFF",
          borderRadius: 20,
          padding: 18,
          boxShadow: "0 10px 30px rgba(0,0,0,0.08)",
          marginBottom: 16,
        }}
      >
        <div style={{ display: "flex", gap: 14, alignItems: "center" }}>
          <img
            src={thumbnailUrl}
            alt={currentSong.title}
            style={{ width: 64, height: 64, borderRadius: 14, objectFit: "cover" }}
          />
          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ fontWeight: 700, fontSize: 15, whiteSpace: "nowrap", overflow: "hidden", textOverflow: "ellipsis" }}>
              {currentSong.title}
            </div>
            <div style={{ color: "#7C8190", fontSize: 13 }}>{currentSong.artist}</div>
            {currentSong.category && (
              <span
                style={{
                  display: "inline-block",
                  marginTop: 4,
                  fontSize: 11,
                  color: "#E51D2E",
                  background: "#FCE8EA",
                  padding: "2px 8px",
                  borderRadius: 999,
                  fontWeight: 600,
                }}
              >
                {currentSong.category}
              </span>
            )}
          </div>
        </div>

        {/* Seek Bar */}
        <div style={{ marginTop: 14 }}>
          <input
            type="range"
            min={0}
            max={Math.max(duration, 1)}
            value={Math.min(currentTime, Math.max(duration, 1))}
            onChange={handleSeek}
            aria-label="Seek position"
            style={{ width: "100%", accentColor: "#E51D2E" }}
          />
          <div style={{ display: "flex", justifyContent: "space-between", fontSize: 11, color: "#7C8190" }}>
            <span>{formatSeconds(currentTime)}</span>
            <span>{formatSeconds(duration) || currentSong.duration || "--:--"}</span>
          </div>
        </div>

        {/* Transport Controls */}
        <div style={{ display: "flex", alignItems: "center", justifyContent: "center", gap: 16, marginTop: 10 }}>
          <button type="button" onClick={handlePrev} aria-label="Previous track">Prev</button>
          <button
            type="button"
            onClick={togglePlay}
            style={{
              background: "#E51D2E",
              color: "#FFFFFF",
              border: "none",
              borderRadius: 999,
              padding: "10px 24px",
              fontWeight: 700,
              cursor: "pointer",
            }}
          >
            {isPlaying ? "Pause" : "Play"}
          </button>
          <button type="button" onClick={handleNext} aria-label="Next track">Next</button>
        </div>

        {/* Volume & Optional Mini Video Stage (kept mounted for YouTube IFrame reliability) */}
        <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", marginTop: 12, fontSize: 12 }}>
          <label style={{ display: "flex", alignItems: "center", gap: 6 }}>
            Vol
            <input
              type="range"
              min={0}
              max={100}
              value={volume}
              onChange={handleVolume}
              style={{ width: 90, accentColor: "#E51D2E" }}
            />
          </label>
          <button
            type="button"
            onClick={() => setShowVideoPreview((v) => !v)}
            style={{ fontSize: 12, color: "#E51D2E", background: "none", border: "none", cursor: "pointer" }}
          >
            {showVideoPreview ? "Hide Video" : "Show Video"}
          </button>
        </div>

        <div
          style={{
            marginTop: showVideoPreview ? 12 : 0,
            height: showVideoPreview ? 112 : 1,
            width: showVideoPreview ? 200 : 1,
            overflow: "hidden",
            opacity: showVideoPreview ? 1 : 0.01,
            marginLeft: "auto",
            marginRight: "auto",
            borderRadius: 10,
          }}
        >
          <div ref={iframeHostRef} />
        </div>
      </div>

      {/* Track List */}
      <div style={{ background: "#FFFFFF", borderRadius: 20, padding: 8, boxShadow: "0 6px 20px rgba(0,0,0,0.05)" }}>
        {songs.map((song, idx) => {
          const active = idx === currentIndex;
          return (
            <button
              key={song.id}
              type="button"
              onClick={() => setCurrentIndex(idx)}
              style={{
                width: "100%",
                display: "flex",
                alignItems: "center",
                gap: 12,
                padding: 10,
                border: "none",
                borderRadius: 12,
                background: active ? "#FCE8EA" : "transparent",
                textAlign: "left",
                cursor: "pointer",
              }}
            >
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontSize: 14, fontWeight: active ? 700 : 500, color: active ? "#E51D2E" : "#17181E", whiteSpace: "nowrap", overflow: "hidden", textOverflow: "ellipsis" }}>
                  {song.title}
                </div>
                <div style={{ fontSize: 12, color: "#7C8190" }}>{song.artist}</div>
              </div>
              <span style={{ fontSize: 12, color: "#7C8190" }}>{song.duration || ""}</span>
            </button>
          );
        })}
      </div>
    </div>
  );
}
