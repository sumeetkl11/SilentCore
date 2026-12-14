import { useState } from "react";
import { ArrowLeft, Pause, Pencil, Play, RefreshCw, ShieldCheck, Trash2, Zap } from "lucide-react";
import { Link, useNavigate, useParams } from "react-router";
import { ConfirmDialog } from "../../shared/ui/ConfirmDialog";
import { EmptyState } from "../../shared/ui/EmptyState";
import { SeverityBadge } from "../../shared/ui/SeverityBadge";
import { StatCard } from "../../shared/ui/StatCard";
import { StatusBadge } from "../../shared/ui/StatusBadge";
import type { JourneyStepDto } from "../../shared/api/waveDTypes";
import { MonitorFormModal } from "./MonitorFormModal";
import { MonitorSlaAndJourneyPanel } from "./MonitorSlaAndJourneyPanel";
import {
  formatInterval,
  formatTimestamp,
  useCheckNow,
  useDeleteMonitor,
  useMonitorChecks,
  useMonitorDetail,
  useMonitorRollups,
  useUpdateMonitor,
} from "./useMonitors";

export function MonitorDetailPage() {
  const { id = "" } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const [editOpen, setEditOpen] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);

  const detailQuery = useMonitorDetail(id);
  const checksQuery = useMonitorChecks(id, 50);
  const rollupsQuery = useMonitorRollups(id, 48);
  const checkNow = useCheckNow();
  const updateMonitor = useUpdateMonitor();
  const deleteMonitor = useDeleteMonitor();

  const monitor = detailQuery.data;
  const checks = checksQuery.data ?? [];
  const rollups = rollupsQuery.data ?? monitor?.recentRollups ?? [];

  if (detailQuery.isLoading) {
    return (
      <div className="rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6 text-sm text-[var(--pg-text-secondary)]">
        Loading monitor details...
      </div>
    );
  }

  if (detailQuery.isError || !monitor) {
    return (
      <EmptyState
        title="Monitor unavailable"
        description={detailQuery.error instanceof Error ? detailQuery.error.message : "Could not load monitor."}
        action={
          <Link to="/monitors" className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-4 text-sm font-medium">
            <ArrowLeft className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
            <span>Back to monitors</span>
          </Link>
        }
      />
    );
  }

  const totalChecks = rollups.reduce((acc, r) => acc + r.totalChecks, 0);
  const successChecks = rollups.reduce((acc, r) => acc + r.successChecks, 0);
  const avgUptime = totalChecks > 0 ? `${((successChecks / totalChecks) * 100).toFixed(2)}%` : "—";
  const latestLatency = monitor.lastLatencyMs ?? checks[0]?.latencyMs ?? null;

  return (
    <section className="space-y-6">
      <div className="space-y-3">
        <Link to="/monitors" className="inline-flex items-center gap-1.5 text-xs font-medium text-[var(--pg-text-secondary)] hover:text-[var(--pg-text)]">
          <ArrowLeft className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
          <span>Monitors</span>
        </Link>

        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="space-y-1.5">
            <div className="flex flex-wrap items-center gap-2.5">
              <h1 className="text-2xl font-medium tracking-tight">{monitor.name}</h1>
              <StatusBadge state={monitor.healthState} />
              {monitor.latestDriftSeverity && monitor.latestDriftSeverity !== "NONE" ? (
                <SeverityBadge severity={monitor.latestDriftSeverity} />
              ) : null}
            </div>
            <p className="font-mono text-xs text-[var(--pg-text-secondary)]">
              {monitor.httpMethod} {monitor.targetUrl}
            </p>
            <div className="flex flex-wrap items-center gap-2 pt-1">
              <span className="inline-flex items-center gap-1 rounded-md border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5 text-xs text-[var(--pg-text-secondary)]">
                {monitor.presetMode === "KEEP_ALIVE_10M" ? <Zap className="h-3.5 w-3.5 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" /> : null}
                <span>{formatInterval(monitor.intervalSeconds, monitor.presetMode)}</span>
              </span>
              {monitor.headerNamesPreview.map((key) => (
                <span key={key} className="inline-flex items-center gap-1 rounded-md border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-2 py-0.5 font-mono text-xs text-[var(--pg-text-muted)]">
                  <ShieldCheck className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
                  <span>{key}: ••••</span>
                </span>
              ))}
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              disabled={checkNow.isPending}
              onClick={() => checkNow.mutate(monitor.id)}
              className="inline-flex min-h-9 items-center gap-2 rounded-lg bg-[var(--pg-accent)] px-3.5 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50"
            >
              <RefreshCw className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              <span>{checkNow.isPending ? "Checking..." : "Check now"}</span>
            </button>
            <button
              type="button"
              onClick={() => setEditOpen(true)}
              className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-3 text-sm font-medium hover:border-[var(--pg-border-strong)]"
            >
              <Pencil className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              <span>Edit</span>
            </button>
            <button
              type="button"
              disabled={updateMonitor.isPending}
              onClick={() => updateMonitor.mutate({ id: monitor.id, payload: { paused: !monitor.paused } })}
              className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-3 text-sm font-medium hover:border-[var(--pg-border-strong)] disabled:opacity-50"
            >
              {monitor.paused ? <Play className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" /> : <Pause className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />}
              <span>{monitor.paused ? "Resume" : "Pause"}</span>
            </button>
            <button
              type="button"
              onClick={() => setDeleteOpen(true)}
              className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-red-500/35 bg-red-500/10 px-3 text-sm font-medium text-[var(--pg-danger)] hover:bg-red-500/15"
            >
              <Trash2 className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              <span>Delete</span>
            </button>
          </div>
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Latest latency" value={latestLatency !== null ? `${latestLatency} ms` : "—"} subtext={`Degraded > ${monitor.degradedLatencyMs} ms`} />
        <StatCard label="48h uptime" value={avgUptime} tone={totalChecks > 0 ? "ok" : "default"} subtext={`${successChecks}/${totalChecks} checks`} />
        <StatCard label="TLS certificate" value={monitor.sslDaysRemaining !== null ? `${monitor.sslDaysRemaining}d` : "N/A"} tone={monitor.sslDaysRemaining !== null && monitor.sslDaysRemaining <= 14 ? "warn" : "default"} subtext="Days remaining" />
        <StatCard
          label="Schema baseline"
          value={monitor.activeBaseline ? `v${monitor.activeBaseline.version}` : "Learning"}
          subtext={monitor.activeBaseline ? `${monitor.activeBaseline.sampleCount} samples` : monitor.driftDetectionEnabled ? "Needs 5 JSON 2xx" : "Drift disabled"}
        />
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
          <h2 className="mb-3 text-base font-medium">Hourly rollups (48h)</h2>
          {rollups.length === 0 ? (
            <p className="text-sm text-[var(--pg-text-secondary)]">No hourly rollups recorded yet.</p>
          ) : (
            <ul className="divide-y divide-[var(--pg-hairline)] text-xs">
              {rollups.slice(0, 12).map((r) => (
                <li key={r.bucketHour} className="flex items-center justify-between gap-2 py-2">
                  <span className="tabular-nums text-[var(--pg-text-secondary)]">{formatTimestamp(r.bucketHour)}</span>
                  <div className="tabular-nums flex items-center gap-3">
                    <span className="text-[var(--pg-ok)]">{r.uptimePercent.toFixed(1)}%</span>
                    <span className="text-[var(--pg-text-muted)]">p95 {r.p95LatencyMs} ms</span>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="pg-surface overflow-x-auto rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5 lg:col-span-2">
          <h2 className="mb-3 text-base font-medium">Recent check results (48h)</h2>
          {checks.length === 0 ? (
            <p className="text-sm text-[var(--pg-text-secondary)]">No checks recorded yet. Run Check now to execute an immediate probe.</p>
          ) : (
            <table className="w-full border-collapse text-left text-xs">
              <thead>
                <tr className="border-b border-[var(--pg-hairline)] text-[var(--pg-text-secondary)]">
                  <th className="py-2 pr-3 font-medium">Checked at</th>
                  <th className="py-2 pr-3 font-medium">Outcome</th>
                  <th className="py-2 pr-3 font-medium">HTTP</th>
                  <th className="py-2 pr-3 font-medium">Latency</th>
                  <th className="py-2 font-medium">Drift</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--pg-hairline)]">
                {checks.map((c) => (
                  <tr key={c.id}>
                    <td className="tabular-nums py-2 pr-3 text-[var(--pg-text-secondary)]">{formatTimestamp(c.checkedAt)}</td>
                    <td className="py-2 pr-3 font-mono">{c.outcome}{c.errorCode ? ` (${c.errorCode})` : ""}</td>
                    <td className="tabular-nums py-2 pr-3">{c.statusCode ?? "—"}</td>
                    <td className="tabular-nums py-2 pr-3">{c.latencyMs} ms</td>
                    <td className="py-2"><SeverityBadge severity={c.driftSeverity} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      </div>

      <MonitorSlaAndJourneyPanel
        monitorId={monitor.id}
        sslDaysRemaining={monitor.sslDaysRemaining}
        sslIssuer={(monitor as typeof monitor & { sslIssuer?: string | null }).sslIssuer}
        sslExpiresAt={(monitor as typeof monitor & { sslExpiresAt?: string | null }).sslExpiresAt}
        initialSteps={(monitor as typeof monitor & { journeySteps?: JourneyStepDto[] }).journeySteps ?? []}
      />

      <MonitorFormModal open={editOpen} monitor={monitor} onClose={() => setEditOpen(false)} />

      <ConfirmDialog
        open={deleteOpen}
        title="Delete monitor"
        description={`Delete "${monitor.name}" and all recorded check history? This cannot be undone.`}
        confirmLabel="Delete monitor"
        destructive
        busy={deleteMonitor.isPending}
        onCancel={() => setDeleteOpen(false)}
        onConfirm={async () => {
          await deleteMonitor.mutateAsync(monitor.id);
          navigate("/monitors", { replace: true });
        }}
      />
    </section>
  );
}
