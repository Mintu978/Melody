import React from 'react';
import { Play, Pause } from 'lucide-react';

export function SongCard({ song, isActive, isPlaying, onSelect }) {
  return (
    <button
      type="button"
      onClick={() => onSelect(song)}
      className={`group flex w-full items-center gap-3 rounded-xl border p-2.5 text-left transition-colors ${
        isActive
          ? 'border-[#1DB954]/50 bg-[#153120]/70'
          : 'border-[#26262E] bg-[#18181C] hover:bg-[#222228]'
      }`}
    >
      <div className="relative h-12 w-12 shrink-0 overflow-hidden rounded-lg bg-[#222228]">
        <img
          src={song.thumbnail}
          alt={song.title}
          loading="lazy"
          decoding="async"
          className="h-full w-full object-cover"
        />
        <span
          className={`absolute inset-0 flex items-center justify-center bg-black/50 transition-opacity ${
            isActive ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'
          }`}
        >
          {isActive && isPlaying ? (
            <Pause className="h-4 w-4 fill-[#1DB954] text-[#1DB954]" />
          ) : (
            <Play className="h-4 w-4 fill-white text-white" />
          )}
        </span>
      </div>

      <div className="min-w-0 flex-1">
        <p className={`truncate text-sm font-semibold ${isActive ? 'text-[#1DB954]' : 'text-white'}`}>
          {song.title}
        </p>
        <p className="truncate text-xs text-[#B3B3C0]">{song.artist}</p>
      </div>

      <div className="shrink-0 text-right">
        <span className="rounded-full bg-[#222228] px-2 py-0.5 text-[10px] font-medium text-[#B3B3C0]">
          {song.category}
        </span>
        {song.duration && (
          <p className="mt-1 font-mono text-[10px] text-[#7D7D8C]">{song.duration}</p>
        )}
      </div>
    </button>
  );
}
