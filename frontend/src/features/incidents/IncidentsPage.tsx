import { useState } from "react";
import { AlertCircle, Download, RefreshCw } from "lucide-react";
import { Link } from "react-router";
import type { IncidentKind, IncidentStatus, IncidentSummaryDto } from "../../shared/api/types";
import { EmptyState } from "../../shared/ui/EmptyState";
import { SeverityBadge } from "../../shared/ui/SeverityBadge";
import { SkeletonCard } from "../../shared/ui/SkeletonCard";
import { StatCard } from "../../shared/ui/StatCard";
import { exportCsv, exportJson, type CsvColumn } from "../../shared/utils/exportData";
import { useIncidents } from "./useIncidents";

const STATUS_OPTIONS: Array<{ value: IncidentStatus | ""; label: string }> = [
  { value: "", label: "All statuses" },
  { value: "OPEN", label: "Open" },
  { value: "ACKNOWLEDGED", label: "Acknowledged" },
  { value: "RESOLVED", label: "Resolved" },
];

const KIND_OPTIONS: Array<{ value: IncidentKind | ""; label: string }> = [
  { value: "", label: "All kinds" },
  { value: "DOWNTIME", label: "Downtime" },
  { value: "SCHEMA_DRIFT", label: "Schema drift" },
  { value: "SSL_EXPIRY", label: "SSL expiry" },
];

const KIND_LABELS: Record<IncidentKind, string> = {
  DOWNTIME: "Downtime",
  SCHEMA_DRIFT: "Schema drift",
  SSL_EXPIRY: "SSL expiry",
};

const STATUS_BADGE: Record<IncidentStatus, { label: string; className: string }> = {
  OPEN: { label: "Open", className: "border-red-500/35 bg-red-500/12 text-[var(--pg-danger)]" },
  ACKNOWLEDGED: { label: "Acknowledged", className: "border-amber-500/35 bg-amber-500/12 text-[var(--pg-warn)]" },
  RESOLVED: { label: "Resolved", className: "border-emerald-500/30 bg-emerald-500/10 text-[var(--pg-ok)]" },
};

const INCIDENT_CSV_COLUMNS: ReadonlyArray<CsvColumn<IncidentSummaryDto>> = [
  { key: "id", header: "ID" },
  { key: "monitorId", header: "Monitor ID" },
  { key: "monitorName", header: "Monitor" },
  { key: "kind", header: "Kind" },
  { key: "severity", header: "Severity" },
  { key: "status", header: "Status" },
  { key: "summary", header: "Summary" },
  { key: "openedAt", header: "Opened At" },
  { key: "resolvedAt", header: "Resolved At" },
];

const formatTime = (iso: string | null) =>
  iso ? new Date(iso).toLocaleString(undefined, { month: "short", day: "numeric", hour: "2-digit", minute: "2-digit" }) : "—";

const selectClass =
  "min-h-9 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm text-[var(--pg-text)]";

export function IncidentsPage() {
  const [status, setStatus] = useState<IncidentStatus | "">("");
  const [kind, setKind] = useState<IncidentKind | "">("");
  const { data: incidents = [], isLoading, isError, error, refetch, isFetching } = useIncidents({ status, kind });

  const openCount = incidents.filter((i) => i.status === "OPEN").length;
  const driftCount = incidents.filter((i) => i.kind === "SCHEMA_DRIFT").length;
  const criticalCount = incidents.filter((i) => i.severity === "BREAKING" || i.severity === "CRITICAL").length;

  return (
    <div className="pg-enter space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-medium tracking-tight text-[var(--pg-text)]">Incidents</h1>
          <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
            Track downtime transitions, structural schema drift, and SSL expiry alerts.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            disabled={incidents.length === 0}
            onClick={() => exportCsv(incidents, INCIDENT_CSV_COLUMNS, "pulseguard-incidents")}
            className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-3 text-xs font-medium hover:border-[var(--pg-border-strong)] disabled:opacity-45"
          >
            <Download className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            <span>Export CSV</span>
          </button>
          <button
            type="button"
            disabled={incidents.length === 0}
            onClick={() => exportJson(incidents, "pulseguard-incidents")}
            className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-3 text-xs font-medium hover:border-[var(--pg-border-strong)] disabled:opacity-45"
          >
            <Download className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            <span>Export JSON</span>
          </button>
          <button
            type="button"
            onClick={() => void refetch()}
            disabled={isFetching}
            className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm font-medium text-[var(--pg-text)] hover:border-[var(--pg-border-strong)] disabled:opacity-50"
          >
            <RefreshCw className={`h-4 w-4 ${isFetching ? "animate-spin" : ""}`} strokeWidth={1.5} aria-hidden="true" />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Matching incidents" value={incidents.length} />
        <StatCard label="Open" value={openCount} tone={openCount > 0 ? "danger" : "ok"} />
        <StatCard label="Schema drift" value={driftCount} tone={driftCount > 0 ? "warn" : "default"} />
        <StatCard label="Breaking / critical" value={criticalCount} tone={criticalCount > 0 ? "danger" : "default"} />
      </div>

      <div className="pg-surface flex flex-wrap items-end gap-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-4">
        <label className="flex flex-col gap-1.5 text-xs font-medium text-[var(--pg-text-secondary)]">
          <span>Status</span>
          <select value={status} onChange={(e) => setStatus(e.target.value as IncidentStatus | "")} className={selectClass}>
            {STATUS_OPTIONS.map((o) => <option key={o.label} value={o.value}>{o.label}</option>)}
          </select>
        </label>
        <label className="flex flex-col gap-1.5 text-xs font-medium text-[var(--pg-text-secondary)]">
          <span>Kind</span>
          <select value={kind} onChange={(e) => setKind(e.target.value as IncidentKind | "")} className={selectClass}>
            {KIND_OPTIONS.map((o) => <option key={o.label} value={o.value}>{o.label}</option>)}
          </select>
        </label>
        {(status || kind) && (
          <button
            type="button"
            onClick={() => {
              setStatus("");
              setKind("");
            }}
            className="min-h-9 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm text-[var(--pg-text-secondary)] hover:border-[var(--pg-border-strong)] hover:text-[var(--pg-text)]"
          >
            Clear filters
          </button>
        )}
      </div>

      {isLoading ? (
        <SkeletonCard count={3} label="Loading incidents..." />
      ) : isError ? (
        <div role="alert" className="flex items-center justify-between gap-4 rounded-xl border border-red-500/35 bg-red-500/10 p-4 text-sm text-[var(--pg-danger)]">
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            {error instanceof Error ? error.message : "Unable to load incidents."}
          </span>
          <button type="button" onClick={() => void refetch()} className="min-h-8 rounded-lg border border-red-500/40 px-3 text-xs font-medium">
            Retry
          </button>
        </div>
      ) : incidents.length === 0 ? (
        <EmptyState
          title="No incidents match these filters"
          description="Monitors are operating within expected status codes, latency bounds, and JSON schema baselines."
        />
      ) : (
        <div className="pg-surface overflow-x-auto rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)]">
          <table className="w-full border-collapse text-left text-sm">
            <thead className="border-b border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-xs font-medium text-[var(--pg-text-secondary)]">
              <tr>
                <th scope="col" className="px-4 py-3">Incident</th>
                <th scope="col" className="px-4 py-3">Monitor</th>
                <th scope="col" className="px-4 py-3">Kind</th>
                <th scope="col" className="px-4 py-3">Severity</th>
                <th scope="col" className="px-4 py-3">Status</th>
                <th scope="col" className="px-4 py-3">Opened</th>
                <th scope="col" className="px-4 py-3">Resolved</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[var(--pg-hairline)]">
              {incidents.map((incident) => {
                const statusMeta = STATUS_BADGE[incident.status];
                return (
                  <tr key={incident.id} className="hover:bg-[var(--pg-raised)]/50">
                    <td className="px-4 py-3">
                      <Link to={`/incidents/${incident.id}`} className="font-medium text-[var(--pg-text)] hover:text-[var(--pg-accent)]">
                        {incident.summary}
                      </Link>
                    </td>
                    <td className="px-4 py-3 text-[var(--pg-text-secondary)]">{incident.monitorName ?? incident.monitorId}</td>
                    <td className="px-4 py-3 font-mono text-xs text-[var(--pg-text-secondary)]">{KIND_LABELS[incident.kind]}</td>
                    <td className="px-4 py-3"><SeverityBadge severity={incident.severity} /></td>
                    <td className="px-4 py-3">
                      <span className={`pg-badge inline-flex items-center rounded-md border px-2 py-0.5 text-xs font-medium ${statusMeta.className}`}>
                        {statusMeta.label}
                      </span>
                    </td>
                    <td className="tabular-nums px-4 py-3 text-xs text-[var(--pg-text-secondary)]">{formatTime(incident.openedAt)}</td>
                    <td className="tabular-nums px-4 py-3 text-xs text-[var(--pg-text-muted)]">{formatTime(incident.resolvedAt)}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
