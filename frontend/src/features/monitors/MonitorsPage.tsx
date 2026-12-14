import { useMemo, useState } from "react";
import { Download, Pause, Play, Plus, RefreshCw, Search, Trash2, Zap } from "lucide-react";
import { Link } from "react-router";
import type { HealthState, MonitorSummaryDto, PresetMode } from "../../shared/api/types";
import { useUiStore } from "../../shared/store/uiStore";
import { ConfirmDialog } from "../../shared/ui/ConfirmDialog";
import { EmptyState } from "../../shared/ui/EmptyState";
import { SeverityBadge } from "../../shared/ui/SeverityBadge";
import { SkeletonCard } from "../../shared/ui/SkeletonCard";
import { StatCard } from "../../shared/ui/StatCard";
import { StatusBadge } from "../../shared/ui/StatusBadge";
import { exportCsv, exportJson, type CsvColumn } from "../../shared/utils/exportData";
import { useMonitorGroups } from "../workspaces/useWorkspaces";
import { MonitorFormModal } from "./MonitorFormModal";
import { MonitorGroupCards } from "./MonitorGroupCards";
import { formatInterval, useCheckNow, useDeleteMonitor, useMonitorsList, useUpdateMonitor } from "./useMonitors";

const HEALTH_STATES: Array<{ value: HealthState | ""; label: string }> = [
  { value: "", label: "All states" },
  { value: "UP", label: "Up" },
  { value: "DEGRADED", label: "Degraded" },
  { value: "CONFIRMED_DOWN", label: "Confirmed down" },
  { value: "RECOVERED", label: "Recovered" },
  { value: "PAUSED", label: "Paused" },
  { value: "PENDING", label: "Pending" },
];

const MONITOR_CSV_COLUMNS: ReadonlyArray<CsvColumn<MonitorSummaryDto>> = [
  { key: "id", header: "ID" },
  { key: "name", header: "Name" },
  { key: "httpMethod", header: "Method" },
  { key: "targetUrl", header: "Target URL" },
  { key: "presetMode", header: "Preset" },
  { key: "intervalSeconds", header: "Interval (s)" },
  { key: "healthState", header: "Health State" },
  { key: "latestDriftSeverity", header: "Drift Severity" },
  { key: "lastLatencyMs", header: "Last Latency (ms)" },
  { key: "sslDaysRemaining", header: "TLS Days Remaining" },
  { key: "paused", header: "Paused" },
];

export function MonitorsPage() {
  const healthStateFilter = useUiStore((s) => s.healthStateFilter);
  const presetFilter = useUiStore((s) => s.presetFilter);
  const searchQuery = useUiStore((s) => s.searchQuery);
  const createMonitorOpen = useUiStore((s) => s.createMonitorOpen);
  const setHealthStateFilter = useUiStore((s) => s.setHealthStateFilter);
  const setPresetFilter = useUiStore((s) => s.setPresetFilter);
  const setSearchQuery = useUiStore((s) => s.setSearchQuery);
  const setCreateMonitorOpen = useUiStore((s) => s.setCreateMonitorOpen);

  const [deleteTarget, setDeleteTarget] = useState<MonitorSummaryDto | null>(null);
  const monitorsQuery = useMonitorsList({ state: healthStateFilter, presetMode: presetFilter });
  const groupsQuery = useMonitorGroups();
  const checkNow = useCheckNow();
  const updateMonitor = useUpdateMonitor();
  const deleteMonitor = useDeleteMonitor();

  const monitors = monitorsQuery.data ?? [];
  const filtered = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return monitors;
    return monitors.filter((m) => m.name.toLowerCase().includes(q) || m.targetUrl.toLowerCase().includes(q));
  }, [monitors, searchQuery]);

  const healthyCount = monitors.filter((m) => m.healthState === "UP" || m.healthState === "RECOVERED").length;
  const attentionCount = monitors.filter((m) => m.healthState === "DEGRADED" || m.healthState === "CONFIRMED_DOWN").length;
  const keepAliveCount = monitors.filter((m) => m.presetMode === "KEEP_ALIVE_10M").length;

  return (
    <section className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-medium tracking-tight">Monitors</h1>
          <p className="text-sm text-[var(--pg-text-secondary)]">
            Endpoint uptime, 10-minute Keep-Alive pings, and silent schema drift tracking.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            disabled={filtered.length === 0}
            onClick={() => exportCsv(filtered, MONITOR_CSV_COLUMNS, "pulseguard-monitors")}
            className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-3 text-xs font-medium hover:border-[var(--pg-border-strong)] disabled:opacity-45"
          >
            <Download className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            <span>Export CSV</span>
          </button>
          <button
            type="button"
            disabled={filtered.length === 0}
            onClick={() => exportJson(filtered, "pulseguard-monitors")}
            className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-3 text-xs font-medium hover:border-[var(--pg-border-strong)] disabled:opacity-45"
          >
            <Download className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            <span>Export JSON</span>
          </button>
          <button
            type="button"
            onClick={() => setCreateMonitorOpen(true)}
            className="inline-flex min-h-9 items-center gap-2 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90"
          >
            <Plus className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
            <span>New monitor</span>
          </button>
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Total monitors" value={monitors.length} subtext={`${monitors.filter((m) => !m.paused).length} active`} />
        <StatCard label="Healthy" value={healthyCount} tone="ok" subtext="Up or recovered" />
        <StatCard label="Needs attention" value={attentionCount} tone={attentionCount > 0 ? "danger" : "default"} subtext="Degraded or down" />
        <StatCard label="10m Keep-Alive" value={keepAliveCount} subtext="600s sleep prevention" />
      </div>

      <MonitorGroupCards groups={groupsQuery.data ?? []} monitors={monitors} />

      <search className="flex flex-wrap items-center gap-3">
        <div className="relative min-w-[220px] flex-1">
          <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-[var(--pg-text-muted)]" strokeWidth={1.5} aria-hidden="true" />
          <input
            type="search"
            aria-label="Filter monitors by name or URL"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search monitors by name or URL..."
            className="min-h-9 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] pr-3 pl-9 text-sm"
          />
        </div>
        <select
          aria-label="Filter by health state"
          value={healthStateFilter}
          onChange={(e) => setHealthStateFilter(e.target.value as HealthState | "")}
          className="min-h-9 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-3 text-sm"
        >
          {HEALTH_STATES.map((opt) => (
            <option key={opt.label} value={opt.value}>{opt.label}</option>
          ))}
        </select>
        <select
          aria-label="Filter by preset mode"
          value={presetFilter}
          onChange={(e) => setPresetFilter(e.target.value as PresetMode | "")}
          className="min-h-9 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-3 text-sm"
        >
          <option value="">All presets</option>
          <option value="STANDARD">Standard</option>
          <option value="KEEP_ALIVE_10M">10-Minute Keep-Alive</option>
        </select>
      </search>

      {monitorsQuery.isLoading ? (
        <SkeletonCard count={3} label="Loading monitors..." />
      ) : monitorsQuery.isError ? (
        <div role="alert" className="rounded-xl border border-red-500/35 bg-red-500/10 p-4 text-sm text-[var(--pg-danger)]">
          {monitorsQuery.error instanceof Error ? monitorsQuery.error.message : "Failed to load monitors"}
        </div>
      ) : filtered.length === 0 ? (
        <EmptyState
          title="No monitors match"
          description={monitors.length === 0 ? "Register an HTTP or 10-Minute Keep-Alive endpoint to begin tracking uptime and schema drift." : "Adjust your health state, preset, or search filter."}
          action={
            monitors.length === 0 ? (
              <button type="button" onClick={() => setCreateMonitorOpen(true)} className="inline-flex min-h-9 items-center gap-2 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)]">
                <Plus className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                <span>Create first monitor</span>
              </button>
            ) : undefined
          }
        />
      ) : (
        <div className="pg-surface overflow-x-auto rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)]">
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
              {filtered.map((m) => (
                <tr key={m.id} className="hover:bg-[var(--pg-raised)]/40">
                  <td className="px-4 py-3">
                    <Link to={`/monitors/${m.id}`} className="font-medium text-[var(--pg-text)] hover:text-[var(--pg-accent)]">{m.name}</Link>
                    <p className="max-w-[320px] truncate font-mono text-xs text-[var(--pg-text-muted)]">{m.httpMethod} {m.targetUrl}</p>
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <StatusBadge state={m.healthState} />
                      {m.latestDriftSeverity && m.latestDriftSeverity !== "NONE" ? <SeverityBadge severity={m.latestDriftSeverity} /> : null}
                    </div>
                  </td>
                  <td className="tabular-nums px-4 py-3 text-xs text-[var(--pg-text-secondary)]">
                    <span className="inline-flex items-center gap-1">
                      {m.presetMode === "KEEP_ALIVE_10M" ? <Zap className="h-3.5 w-3.5 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" /> : null}
                      <span>{formatInterval(m.intervalSeconds, m.presetMode)}</span>
                    </span>
                  </td>
                  <td className="tabular-nums px-4 py-3 text-xs text-[var(--pg-text-secondary)]">{m.lastLatencyMs != null ? `${m.lastLatencyMs} ms` : "—"}</td>
                  <td className={`tabular-nums px-4 py-3 text-xs ${m.sslDaysRemaining !== null && m.sslDaysRemaining <= 14 ? "text-[var(--pg-warn)]" : "text-[var(--pg-text-secondary)]"}`}>
                    {m.sslDaysRemaining !== null ? `${m.sslDaysRemaining}d` : "—"}
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex items-center justify-end gap-1">
                      <button type="button" disabled={checkNow.isPending} onClick={() => checkNow.mutate(m.id)} aria-label={`Check ${m.name} now`} className="rounded-lg p-2 text-[var(--pg-text-secondary)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-text)] disabled:opacity-50">
                        <RefreshCw className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                      </button>
                      <button type="button" disabled={updateMonitor.isPending} onClick={() => updateMonitor.mutate({ id: m.id, payload: { paused: !m.paused } })} aria-label={m.paused ? `Resume ${m.name}` : `Pause ${m.name}`} className="rounded-lg p-2 text-[var(--pg-text-secondary)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-text)] disabled:opacity-50">
                        {m.paused ? <Play className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" /> : <Pause className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />}
                      </button>
                      <button type="button" onClick={() => setDeleteTarget(m)} aria-label={`Delete ${m.name}`} className="rounded-lg p-2 text-[var(--pg-text-secondary)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-danger)]">
                        <Trash2 className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <MonitorFormModal open={createMonitorOpen} onClose={() => setCreateMonitorOpen(false)} />
      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete monitor"
        description={`Delete "${deleteTarget?.name ?? ""}" and all recorded check history? This cannot be undone.`}
        confirmLabel="Delete monitor"
        destructive
        busy={deleteMonitor.isPending}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={async () => {
          if (!deleteTarget) return;
          await deleteMonitor.mutateAsync(deleteTarget.id);
          setDeleteTarget(null);
        }}
      />
    </section>
  );
}
