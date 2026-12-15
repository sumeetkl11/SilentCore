import { useState } from "react";
import { ArrowRight, FlaskConical, Plus, X } from "lucide-react";
import { Link } from "react-router";

const STORAGE_KEY = "pulseguard_hide_beginner_strip";

export function BeginnerGuideStrip({
  hasMonitors,
  onAddMonitor,
}: {
  hasMonitors: boolean;
  onAddMonitor: () => void;
}) {
  const [hidden, setHidden] = useState<boolean>(() => {
    try {
      return typeof window !== "undefined" && window.localStorage.getItem(STORAGE_KEY) === "1";
    } catch {
      return false;
    }
  });

  if (hidden) return null;

  const dismiss = () => {
    setHidden(true);
    try {
      window.localStorage.setItem(STORAGE_KEY, "1");
    } catch {
      // Ignore storage errors in restricted contexts.
    }
  };

  return (
    <aside
      aria-label="Getting started steps"
      className="pg-surface flex flex-wrap items-center justify-between gap-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-4 py-3 text-xs"
    >
      <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
        <span className="font-medium text-[var(--pg-text-secondary)]">Quick flow:</span>
        <span className="inline-flex items-center gap-1.5">
          <span className="font-mono font-medium text-[var(--pg-ok)]">1.</span>
          <span>Add Frontend + Backend URL</span>
        </span>
        <ArrowRight className="h-3.5 w-3.5 text-[var(--pg-text-muted)]" strokeWidth={1.5} aria-hidden="true" />
        <span className="inline-flex items-center gap-1.5">
          <span className="font-mono font-medium text-[var(--pg-ok)]">2.</span>
          <span>Stay awake every 10m</span>
        </span>
        <ArrowRight className="h-3.5 w-3.5 text-[var(--pg-text-muted)]" strokeWidth={1.5} aria-hidden="true" />
        <span className="inline-flex items-center gap-1.5">
          <span className="font-mono font-medium text-[var(--pg-ok)]">3.</span>
          <span>Catch silent JSON drift</span>
        </span>
      </div>

      <div className="flex items-center gap-2">
        {!hasMonitors ? (
          <button
            type="button"
            onClick={onAddMonitor}
            className="inline-flex min-h-8 items-center gap-1 rounded-lg bg-[var(--pg-raised)] px-2.5 font-medium text-[var(--pg-text)] hover:opacity-90"
          >
            <Plus className="h-3.5 w-3.5 text-[var(--pg-ok)]" strokeWidth={1.5} aria-hidden="true" />
            <span>Add first stack</span>
          </button>
        ) : null}
        <Link
          to="/chaos"
          className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] px-2.5 font-medium text-[var(--pg-text-secondary)] hover:border-[var(--pg-border-strong)] hover:text-[var(--pg-text)]"
        >
          <FlaskConical className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
          <span>Try Chaos Studio</span>
        </Link>
        <button
          type="button"
          onClick={dismiss}
          aria-label="Dismiss quick flow guide"
          className="rounded-lg p-1.5 text-[var(--pg-text-muted)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-text)]"
        >
          <X className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
        </button>
      </div>
    </aside>
  );
}
