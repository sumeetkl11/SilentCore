import { useMemo, useState } from "react";
import { Download, Plus, Search } from "lucide-react";
import type { HealthState, MonitorSummaryDto, PresetMode } from "../../shared/api/types";
import { useUiStore } from "../../shared/store/uiStore";
import { ConfirmDialog } from "../../shared/ui/ConfirmDialog";
import { EmptyState } from "../../shared/ui/EmptyState";
import { SkeletonCard } from "../../shared/ui/SkeletonCard";
import { StatCard } from "../../shared/ui/StatCard";
import { exportCsv, exportJson, type CsvColumn } from "../../shared/utils/exportData";
import { useMonitorGroups } from "../workspaces/useWorkspaces";
import { BeginnerGuideStrip } from "./BeginnerGuideStrip";
import { DashboardTelemetryPanel } from "./DashboardTelemetryPanel";
import { MonitorFormModal } from "./MonitorFormModal";
import { MonitorGroupCards } from "./MonitorGroupCards";
import { MonitorsTable } from "./MonitorsTable";
import { useCheckNow, useDeleteMonitor, useMonitorsList, useUpdateMonitor } from "./useMonitors";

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
  const latencies = monitors.map((m) => m.lastLatencyMs).filter((ms): ms is number => typeof ms === "number");
  const avgLatency = latencies.length > 0 ? `${Math.round(latencies.reduce((a, b) => a + b, 0) / latencies.length)} ms` : "—";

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

      <BeginnerGuideStrip hasMonitors={monitors.length > 0} onAddMonitor={() => setCreateMonitorOpen(true)} />

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Endpoints awake" value={monitors.length > 0 ? `${healthyCount} / ${monitors.length}` : "0"} tone={healthyCount > 0 ? "ok" : "default"} subtext={`${keepAliveCount} on 10m Keep-Alive`} />
        <StatCard label="Avg response" value={avgLatency} subtext={latencies.length > 0 ? `Across ${latencies.length} active check(s)` : "Waiting for first check"} />
        <StatCard label="Total monitors" value={monitors.length} subtext={`${monitors.filter((m) => !m.paused).length} active scheduled`} />
        <StatCard label="Needs attention" value={attentionCount} tone={attentionCount > 0 ? "danger" : "ok"} subtext={attentionCount > 0 ? "Degraded or down" : "All contracts nominal"} />
      </div>

      <DashboardTelemetryPanel monitors={monitors} />

      <MonitorGroupCards groups={groupsQuery.data ?? []} monitors={monitors} />

      <search className="flex flex-wrap items-center gap-3">
        <div className="relative min-w-[220px] flex-1">
          <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-[var(--pg-text-muted)]" strokeWidth={1.5} aria-hidden="true" />
          <input
            type="search"
            aria-label="Filter monitors by name or URL"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search monitors by name or URL"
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
        <MonitorsTable
          monitors={filtered}
          busyCheck={checkNow.isPending}
          busyToggle={updateMonitor.isPending}
          onCheckNow={(id) => checkNow.mutate(id)}
          onTogglePause={(m) => updateMonitor.mutate({ id: m.id, payload: { paused: !m.paused } })}
          onDelete={setDeleteTarget}
        />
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
