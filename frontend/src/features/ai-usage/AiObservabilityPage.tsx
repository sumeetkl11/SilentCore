import { useState } from "react";
import { AlertCircle, RefreshCw } from "lucide-react";
import { Link } from "react-router";
import type { AiUsageLogDto } from "../../shared/api/types";
import { EmptyState } from "../../shared/ui/EmptyState";
import { StatCard } from "../../shared/ui/StatCard";
import { useAiUsage } from "./useAiUsage";

const WINDOW_OPTIONS = [
  { value: 7, label: "Last 7 days" },
  { value: 30, label: "Last 30 days" },
  { value: 90, label: "Last 90 days" },
] as const;

const OPERATION_LABELS: Record<AiUsageLogDto["operationType"], string> = {
  DRIFT_EXPLAIN: "Drift explain",
  INCIDENT_EMBED: "Incident embed",
  SIMILARITY_QUERY: "Similarity query",
  ASSISTANT_CHAT: "AI assistant",
};

const formatDate = (iso: string) =>
  new Date(iso).toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });

const formatUsd = (amount: number) => `$${amount.toFixed(6)}`;

const formatRate = (rate: number) => `${(rate * 100).toFixed(1)}%`;

export function AiObservabilityPage({ embedded = false }: { embedded?: boolean }) {
  const [days, setDays] = useState<number>(30);
  const { data, isLoading, isError, error, refetch, isFetching } = useAiUsage(days);

  const logs = data?.logs ?? [];
  const totalTokens = data?.totalTokens ?? 0;
  const cacheHitRate = data?.cacheHitRate ?? 0;
  const estimatedCostUsd = data?.estimatedCostUsd ?? 0;
  const cachedCount = logs.filter((log) => log.cacheHit).length;

  return (
    <div className="pg-enter space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          {embedded ? (
            <h2 className="text-base font-medium tracking-tight text-[var(--pg-text)]">
              Estimated PulseGuard AI Activity
            </h2>
          ) : (
            <h1 className="text-xl font-medium tracking-tight text-[var(--pg-text)]">AI usage</h1>
          )}
          <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
            Estimated PulseGuard AI Activity (not live Google Cloud Billing). Tracks token counts, cache hits, and latency.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <label className="sr-only" htmlFor="ai-usage-window">
            Time window
          </label>
          <select
            id="ai-usage-window"
            value={days}
            onChange={(e) => setDays(Number(e.target.value))}
            className="min-h-9 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm text-[var(--pg-text)]"
          >
            {WINDOW_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>

          <button
            type="button"
            onClick={() => void refetch()}
            disabled={isFetching}
            className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm font-medium text-[var(--pg-text)] transition-colors duration-150 hover:border-[var(--pg-border-strong)] disabled:opacity-50"
          >
            <RefreshCw className={`h-4 w-4 ${isFetching ? "animate-spin" : ""}`} strokeWidth={1.5} aria-hidden="true" />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          label="Total tokens"
          value={totalTokens.toLocaleString()}
          subtext={`Last ${days} days`}
        />
        <StatCard
          label="Cache hit rate"
          value={formatRate(cacheHitRate)}
          subtext={`${cachedCount} cached of ${logs.length} calls`}
          tone={cacheHitRate >= 0.5 ? "ok" : "default"}
        />
        <StatCard
          label="Estimated cost"
          value={formatUsd(estimatedCostUsd)}
          subtext="Estimated (not live GCP billing)"
        />
        <StatCard
          label="Invocations"
          value={logs.length}
          subtext="Logged operations"
        />
      </div>

      {isLoading ? (
        <div className="pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6 text-sm text-[var(--pg-text-secondary)]">
          Loading AI usage telemetry...
        </div>
      ) : isError ? (
        <div
          role="alert"
          className="flex items-center justify-between gap-4 rounded-xl border border-red-500/35 bg-red-500/10 p-4 text-sm text-[var(--pg-danger)]"
        >
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            {error instanceof Error ? error.message : "Unable to load AI usage logs."}
          </span>
          <button
            type="button"
            onClick={() => void refetch()}
            className="min-h-8 rounded-lg border border-red-500/40 px-3 text-xs font-medium"
          >
            Retry
          </button>
        </div>
      ) : logs.length === 0 ? (
        <EmptyState
          title="No AI invocations recorded"
          description="Explanations for schema drift incidents, AI assistant chats, and resolution embeddings will appear here once triggered."
        />
      ) : (
        <div className="pg-surface overflow-x-auto rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)]">
          <table className="w-full border-collapse text-left text-sm">
            <thead className="border-b border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-xs font-medium text-[var(--pg-text-secondary)]">
              <tr>
                <th scope="col" className="px-4 py-3">Timestamp</th>
                <th scope="col" className="px-4 py-3">Operation</th>
                <th scope="col" className="px-4 py-3">Model</th>
                <th scope="col" className="px-4 py-3 text-right">Prompt</th>
                <th scope="col" className="px-4 py-3 text-right">Completion</th>
                <th scope="col" className="px-4 py-3 text-right">Latency</th>
                <th scope="col" className="px-4 py-3">Source</th>
                <th scope="col" className="px-4 py-3 text-right">Cost</th>
                <th scope="col" className="px-4 py-3">Incident</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[var(--pg-hairline)]">
              {logs.map((log) => (
                <tr key={log.id} className="hover:bg-[var(--pg-raised)]/50">
                  <td className="tabular-nums px-4 py-3 text-xs text-[var(--pg-text-secondary)]">
                    {formatDate(log.createdAt)}
                  </td>
                  <td className="px-4 py-3 text-[var(--pg-text)]">
                    {OPERATION_LABELS[log.operationType] ?? log.operationType}
                  </td>
                  <td className="px-4 py-3 font-mono text-xs text-[var(--pg-text-secondary)]">
                    {log.modelName}
                  </td>
                  <td className="tabular-nums px-4 py-3 text-right font-mono text-xs text-[var(--pg-text)]">
                    {log.promptTokens.toLocaleString()}
                  </td>
                  <td className="tabular-nums px-4 py-3 text-right font-mono text-xs text-[var(--pg-text)]">
                    {log.completionTokens.toLocaleString()}
                  </td>
                  <td className="tabular-nums px-4 py-3 text-right font-mono text-xs text-[var(--pg-text-secondary)]">
                    {log.latencyMs} ms
                  </td>
                  <td className="px-4 py-3">
                    <span
                      className={`pg-badge inline-flex items-center rounded-md border px-2 py-0.5 text-xs font-medium ${
                        log.cacheHit
                          ? "border-emerald-500/30 bg-emerald-500/10 text-[var(--pg-ok)]"
                          : "border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-secondary)]"
                      }`}
                    >
                      {log.cacheHit ? "Cache hit" : "Live call"}
                    </span>
                  </td>
                  <td className="tabular-nums px-4 py-3 text-right font-mono text-xs text-[var(--pg-text)]">
                    {formatUsd(log.estimatedCostUsd)}
                  </td>
                  <td className="px-4 py-3 font-mono text-xs">
                    {log.incidentId ? (
                      <Link
                        to={`/incidents/${log.incidentId}`}
                        className="text-[var(--pg-accent)] hover:underline"
                      >
                        {log.incidentId.slice(0, 8)}
                      </Link>
                    ) : (
                      <span className="text-[var(--pg-text-muted)]">—</span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
