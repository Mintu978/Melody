import React, { useEffect, useRef, useState } from 'react';
import { Pause, Play, SkipBack, SkipForward, Video, VideoOff } from 'lucide-react';

function formatTime(sec) {
  if (!Number.isFinite(sec) || sec < 0) return '0:00';
  const mins = Math.floor(sec / 60);
  const rem = Math.floor(sec % 60);
  return `${mins}:${rem.toString().padStart(2, '0')}`;
}

export function YouTubeAudioPlayer({ song, onNext, onPrev, onPlayingChange }) {
  const playerRef = useRef(null);
  const containerId = 'melody-yt-iframe';
  const [ready, setReady] = useState(false);
  const [isPlaying, setIsPlaying] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [showVideo, setShowVideo] = useState(false);

  useEffect(() => {
    if (window.YT?.Player) {
      createPlayer();
      return undefined;
    }

    const existingScript = document.querySelector('script[src="https://www.youtube.com/iframe_api"]');
    if (!existingScript) {
      const tag = document.createElement('script');
      tag.src = 'https://www.youtube.com/iframe_api';
      tag.async = true;
      document.body.appendChild(tag);
    }

    const prevHandler = window.onYouTubeIframeAPIReady;
    window.onYouTubeIframeAPIReady = () => {
      if (typeof prevHandler === 'function') prevHandler();
      createPlayer();
    };

    function createPlayer() {
      if (playerRef.current) return;
      playerRef.current = new window.YT.Player(containerId, {
        width: '100%',
        height: '100%',
        host: 'https://www.youtube-nocookie.com',
        playerVars: {
          playsinline: 1,
          controls: 0,
          modestbranding: 1,
          rel: 0,
          origin: window.location.origin,
        },
        events: {
          onReady: () => setReady(true),
          onStateChange: (ev) => {
            const playing = ev.data === window.YT.PlayerState.PLAYING;
            setIsPlaying(playing);
            onPlayingChange?.(playing);
            if (ev.data === window.YT.PlayerState.ENDED) {
              onNext?.();
            }
          },
        },
      });
    }

    return () => {
      if (playerRef.current?.destroy) {
        playerRef.current.destroy();
        playerRef.current = null;
      }
    };
  }, []);

  useEffect(() => {
    if (!ready || !song?.youtubeId || !playerRef.current?.loadVideoById) return;
    playerRef.current.loadVideoById(song.youtubeId);
    setCurrentTime(0);
    setDuration(0);
  }, [ready, song?.youtubeId]);

  useEffect(() => {
    if (!ready) return undefined;
    const timer = window.setInterval(() => {
      const p = playerRef.current;
      if (!p?.getCurrentTime) return;
      setCurrentTime(Number(p.getCurrentTime()) || 0);
      setDuration(Number(p.getDuration()) || 0);
    }, 500);
    return () => window.clearInterval(timer);
  }, [ready]);

  const togglePlay = () => {
    const p = playerRef.current;
    if (!p) return;
    if (isPlaying) p.pauseVideo();
    else p.playVideo();
  };

  const handleSeek = (e) => {
    const target = Number(e.target.value);
    setCurrentTime(target);
    playerRef.current?.seekTo(target, true);
  };

  return (
    <>
      <div
        className={
          showVideo && song
            ? 'fixed bottom-24 left-4 z-40 h-36 w-64 overflow-hidden rounded-xl border border-[#2E2E36] bg-black shadow-2xl'
            : 'pointer-events-none fixed -left-[9999px] h-px w-px overflow-hidden opacity-0'
        }
      >
        <div id={containerId} className="h-full w-full" />
      </div>

      {song && (
        <footer className="fixed inset-x-0 bottom-0 z-30 border-t border-[#26262E] bg-[#121215]/95 px-4 py-2.5">
          <div className="mx-auto flex max-w-5xl items-center gap-3">
            <img
              src={song.thumbnail}
              alt={song.title}
              className="h-11 w-11 shrink-0 rounded-lg object-cover"
            />
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-semibold text-white">{song.title}</p>
              <p className="truncate text-xs text-[#B3B3C0]">{song.artist}</p>
              <div className="mt-1 flex items-center gap-2">
                <span className="font-mono text-[10px] text-[#7D7D8C]">{formatTime(currentTime)}</span>
                <input
                  type="range"
                  min={0}
                  max={Math.max(1, duration)}
                  step={1}
                  value={Math.min(currentTime, Math.max(1, duration))}
                  onChange={handleSeek}
                  aria-label="Seek audio position"
                  className="h-1 flex-1 cursor-pointer accent-[#1DB954]"
                />
                <span className="font-mono text-[10px] text-[#7D7D8C]">{formatTime(duration)}</span>
              </div>
            </div>

            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={() => setShowVideo((v) => !v)}
                aria-label={showVideo ? 'Hide video' : 'Show video'}
                className="flex h-10 w-10 items-center justify-center rounded-full text-[#B3B3C0] hover:bg-[#222228] hover:text-white"
              >
                {showVideo ? <VideoOff className="h-4 w-4" /> : <Video className="h-4 w-4" />}
              </button>
              <button
                type="button"
                onClick={onPrev}
                aria-label="Previous song"
                className="flex h-10 w-10 items-center justify-center rounded-full text-white hover:bg-[#222228]"
              >
                <SkipBack className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={togglePlay}
                aria-label={isPlaying ? 'Pause' : 'Play'}
                className="flex h-11 w-11 items-center justify-center rounded-full bg-[#1DB954] text-[#0A0D0B] shadow hover:bg-[#1ED760]"
              >
                {isPlaying ? <Pause className="h-5 w-5 fill-current" /> : <Play className="h-5 w-5 fill-current" />}
              </button>
              <button
                type="button"
                onClick={onNext}
                aria-label="Next song"
                className="flex h-10 w-10 items-center justify-center rounded-full text-white hover:bg-[#222228]"
              >
                <SkipForward className="h-4 w-4" />
              </button>
            </div>
          </div>
        </footer>
      )}
    </>
  );
}
