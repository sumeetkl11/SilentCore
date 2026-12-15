import { Pause, Play, RefreshCw, Trash2, Zap } from "lucide-react";
import { Link } from "react-router";
import type { MonitorSummaryDto } from "../../shared/api/types";
import { SeverityBadge } from "../../shared/ui/SeverityBadge";
import { StatusBadge } from "../../shared/ui/StatusBadge";
import { formatInterval } from "./useMonitors";

export interface MonitorsTableProps {
  monitors: MonitorSummaryDto[];
  busyCheck: boolean;
  busyToggle: boolean;
  onCheckNow: (id: string) => void;
  onTogglePause: (monitor: MonitorSummaryDto) => void;
  onDelete: (monitor: MonitorSummaryDto) => void;
}

export function MonitorsTable({
  monitors,
  busyCheck,
  busyToggle,
  onCheckNow,
  onTogglePause,
  onDelete,
}: MonitorsTableProps) {
  return (
    <div className="pg-surface pg-panel-contain overflow-x-auto rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)]">
      <table className="w-full border-collapse text-left text-sm">
        <thead>
          <tr className="border-b border-[var(--pg-hairline)] text-xs font-medium text-[var(--pg-text-secondary)]">
            <th scope="col" className="px-4 py-3">Monitor</th>
            <th scope="col" className="px-4 py-3">Status</th>
            <th scope="col" className="px-4 py-3">Schedule</th>
            <th scope="col" className="px-4 py-3">Latency</th>
            <th scope="col" className="px-4 py-3">TLS</th>
            <th scope="col" className="px-4 py-3 text-right">Actions</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-[var(--pg-hairline)]">
          {monitors.map((m) => (
            <tr key={m.id} className="transition-colors hover:bg-[var(--pg-raised)]/40">
              <td className="px-4 py-3">
                <div className="flex items-center gap-2">
                  <span
                    className="h-2 w-2 shrink-0 rounded-full"
                    aria-hidden="true"
                    style={{
                      backgroundColor:
                        m.healthState === "UP" || m.healthState === "RECOVERED"
                          ? "var(--pg-ok)"
                          : m.healthState === "DEGRADED"
                            ? "var(--pg-warn)"
                            : m.healthState === "CONFIRMED_DOWN"
                              ? "var(--pg-danger)"
                              : "var(--pg-text-muted)",
                    }}
                  />
                  <Link to={`/monitors/${m.id}`} className="font-medium text-[var(--pg-text)] hover:text-[var(--pg-accent)]">
                    {m.name}
                  </Link>
                </div>
                <p className="max-w-[320px] truncate pl-4 font-mono text-xs text-[var(--pg-text-muted)]">
                  {m.httpMethod} {m.targetUrl}
                </p>
              </td>
              <td className="px-4 py-3">
                <div className="flex flex-wrap items-center gap-1.5">
                  <StatusBadge state={m.healthState} />
                  {m.latestDriftSeverity && m.latestDriftSeverity !== "NONE" ? (
                    <SeverityBadge severity={m.latestDriftSeverity} />
                  ) : null}
                </div>
              </td>
              <td className="tabular-nums px-4 py-3 text-xs text-[var(--pg-text-secondary)]">
                <span className="inline-flex items-center gap-1">
                  {m.presetMode === "KEEP_ALIVE_10M" ? (
                    <Zap className="h-3.5 w-3.5 text-[var(--pg-ok)]" strokeWidth={1.5} aria-hidden="true" />
                  ) : null}
                  <span>{formatInterval(m.intervalSeconds, m.presetMode)}</span>
                </span>
              </td>
              <td className="tabular-nums px-4 py-3 text-xs text-[var(--pg-text-secondary)]">
                {m.lastLatencyMs != null ? `${m.lastLatencyMs} ms` : "—"}
              </td>
              <td
                className={`tabular-nums px-4 py-3 text-xs ${
                  m.sslDaysRemaining !== null && m.sslDaysRemaining <= 14
                    ? "text-[var(--pg-warn)]"
                    : "text-[var(--pg-text-secondary)]"
                }`}
              >
                {m.sslDaysRemaining !== null ? `${m.sslDaysRemaining}d` : "—"}
              </td>
              <td className="px-4 py-3">
                <div className="flex items-center justify-end gap-1">
                  <button
                    type="button"
                    disabled={busyCheck}
                    onClick={() => onCheckNow(m.id)}
                    aria-label={`Check ${m.name} now`}
                    className="rounded-lg p-2 text-[var(--pg-text-secondary)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-text)] disabled:opacity-50"
                  >
                    <RefreshCw className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                  </button>
                  <button
                    type="button"
                    disabled={busyToggle}
                    onClick={() => onTogglePause(m)}
                    aria-label={m.paused ? `Resume ${m.name}` : `Pause ${m.name}`}
                    className="rounded-lg p-2 text-[var(--pg-text-secondary)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-text)] disabled:opacity-50"
                  >
                    {m.paused ? (
                      <Play className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                    ) : (
                      <Pause className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                    )}
                  </button>
                  <button
                    type="button"
                    onClick={() => onDelete(m)}
                    aria-label={`Delete ${m.name}`}
                    className="rounded-lg p-2 text-[var(--pg-text-secondary)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-danger)]"
                  >
                    <Trash2 className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                  </button>
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
