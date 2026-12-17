import { useEffect, useState } from "react";
import { AlertCircle, CheckCircle2, Loader2, RefreshCw } from "lucide-react";
import { Link } from "react-router";
import { ApiError } from "../../shared/api/apiClient";
import type { AssistantMode } from "../ai-usage/useAiUsage";

const THINKING_STEPS: Record<AssistantMode, readonly string[]> = {
  INCIDENT_QA: [
    "Verifying active LLM provider key and quota",
    "Loading owned incident structural diff and last 5 checks",
    "Checking resolved incident history for matching patterns",
    "Writing the diagnosis",
  ],
  HELP_GUIDE: [
    "Verifying active LLM provider key and quota",
    "Loading SilentCore setup and monitoring rules",
    "Writing the guide response",
  ],
};

export function AssistantThinkingPanel({ mode }: { mode: AssistantMode }) {
  const steps = THINKING_STEPS[mode];
  const [activeIdx, setActiveIdx] = useState(0);

  useEffect(() => {
    setActiveIdx(0);
    const id = window.setInterval(() => {
      setActiveIdx((prev) => (prev < steps.length - 1 ? prev + 1 : prev));
    }, 950);
    return () => window.clearInterval(id);
  }, [mode, steps.length]);

  return (
    <div
      role="status"
      aria-live="polite"
      className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-3.5 text-xs"
    >
      <div className="flex items-center gap-2 font-medium text-[var(--pg-text)]">
        <Loader2 className="h-4 w-4 animate-spin text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
        <span>Working on your answer</span>
      </div>
      <ul className="mt-2.5 space-y-1.5 pl-1">
        {steps.map((label, idx) => {
          const done = idx < activeIdx;
          const active = idx === activeIdx;
          return (
            <li
              key={label}
              className={`flex items-center gap-2 ${
                done
                  ? "text-[var(--pg-ok)]"
                  : active
                    ? "font-medium text-[var(--pg-text)]"
                    : "text-[var(--pg-text-muted)]"
              }`}
            >
              {done ? (
                <CheckCircle2 className="h-3.5 w-3.5 shrink-0" strokeWidth={1.5} aria-hidden="true" />
              ) : active ? (
                <Loader2 className="h-3.5 w-3.5 shrink-0 animate-spin text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
              ) : (
                <span className="mx-1 inline-block h-1.5 w-1.5 rounded-full bg-current" aria-hidden="true" />
              )}
              <span>{label}</span>
            </li>
          );
        })}
      </ul>
    </div>
  );
}

interface AssistantErrorBannerProps {
  error: unknown;
  onRetry?: () => void;
}

export function AssistantErrorBanner({ error, onRetry }: AssistantErrorBannerProps) {
  const apiErr = error instanceof ApiError ? error : null;
  const message =
    error instanceof Error && error.message
      ? error.message
      : "AI provider could not connect or respond; core monitoring remains unaffected.";

  return (
    <div
      role="alert"
      className="space-y-2.5 rounded-xl border border-[var(--pg-danger)]/35 bg-[var(--pg-danger)]/10 p-4 text-sm text-[var(--pg-danger)]"
    >
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="flex items-start gap-2">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
          <div className="space-y-1">
            <p className="font-medium">
              AI request failed{apiErr ? ` (HTTP ${apiErr.status}${apiErr.errorCode ? ` · ${apiErr.errorCode}` : ""})` : ""}
            </p>
            <p className="text-xs opacity-90">{message}</p>
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {onRetry ? (
            <button
              type="button"
              onClick={onRetry}
              className="inline-flex items-center gap-1.5 rounded-md border border-[var(--pg-danger)]/40 px-2.5 py-1 text-xs font-medium transition-colors hover:bg-[var(--pg-danger)]/15"
            >
              <RefreshCw className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
              <span>Retry</span>
            </button>
          ) : null}
          <Link
            to="/settings"
            className="rounded-md border border-[var(--pg-danger)]/40 px-2.5 py-1 text-xs font-medium underline underline-offset-2 transition-colors hover:bg-[var(--pg-danger)]/15"
          >
            Check key and model in Settings
          </Link>
        </div>
      </div>
    </div>
  );
}
