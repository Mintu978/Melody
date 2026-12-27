import React from 'react';
import { Loader2, PauseCircle } from 'lucide-react';

export function SeederStatusBadge({ status }) {
  if (!status || !status.visible || status.completed) return null;

  const synced = Number(status.totalSynced || 0).toLocaleString();
  const target = Number(status.targetCount || 10000).toLocaleString();
  const label = status.quotaPaused
    ? `Sync paused (daily quota): ${synced} / ${target}`
    : `Syncing library: ${synced} / ${target}`;

  return (
    <div
      role="status"
      aria-live="polite"
      className="fixed bottom-24 right-4 z-40 flex items-center gap-2 rounded-full border border-[#2E2E36] bg-[#18181C]/95 px-3 py-1.5 text-[11px] font-medium text-[#B3B3C0] shadow-lg"
    >
      {status.running ? (
        <Loader2 className="h-3.5 w-3.5 animate-spin text-[#1DB954]" />
      ) : (
        <PauseCircle className="h-3.5 w-3.5 text-amber-400" />
      )}
      <span>{label}</span>
    </div>
  );
}
