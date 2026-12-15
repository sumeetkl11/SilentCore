import { useEffect, useState } from "react";
import { Activity, AlertTriangle, ArrowRight, CheckCircle2, FlaskConical } from "lucide-react";
import { Link } from "react-router";
import type { MonitorSummaryDto } from "../../shared/api/types";
import { LiveTelemetryChart, type TelemetryPoint, type UptimeBucket } from "../../shared/ui/LiveTelemetryChart";
import { SeverityBadge } from "../../shared/ui/SeverityBadge";
import { useIncidents } from "../incidents/useIncidents";
import { useMonitorChecks, useMonitorRollups } from "./useMonitors";

const SAMPLE_PREVIEW: TelemetryPoint[] = [
  { label: "17:10", latencyMs: 138, ok: true },
  { label: "17:20", latencyMs: 146, ok: true },
  { label: "17:30", latencyMs: 132, ok: true },
  { label: "17:40", latencyMs: 158, ok: true },
  { label: "17:50", latencyMs: 141, ok: true },
  { label: "Now", latencyMs: 136, ok: true },
];

const fmtShortTime = (iso: string) => {
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleTimeString(undefined, { hour: "2-digit", minute: "2-digit" });
};

export function DashboardTelemetryPanel({ monitors }: { monitors: MonitorSummaryDto[] }) {
  const [selectedId, setSelectedId] = useState<string>("");
  const activeMonitor = monitors.find((m) => m.id === selectedId) ?? monitors[0];
  const targetId = activeMonitor?.id ?? "";

  useEffect(() => {
    if (!selectedId && monitors[0]?.id) setSelectedId(monitors[0].id);
  }, [monitors, selectedId]);

  const checksQuery = useMonitorChecks(targetId, 24);
  const rollupsQuery = useMonitorRollups(targetId, 24);
  const openIncidentsQuery = useIncidents({ status: "OPEN" });
  const recentIncidentsQuery = useIncidents({});

  const livePoints: TelemetryPoint[] = (checksQuery.data ?? [])
    .slice()
    .reverse()
    .map((c) => ({
      label: fmtShortTime(c.checkedAt),
      latencyMs: c.latencyMs,
      ok: c.outcome === "SUCCESS" || c.outcome === "DEGRADED_LATENCY",
    }));

  const uptimeBuckets: UptimeBucket[] = (rollupsQuery.data ?? []).map((r) => ({
    label: fmtShortTime(r.bucketHour),
    uptimePercent: r.uptimePercent,
    p95Ms: r.p95LatencyMs,
  }));

  const recentIncidents =
    (openIncidentsQuery.data?.length ?? 0) > 0 ? openIncidentsQuery.data! : (recentIncidentsQuery.data ?? []).slice(0, 3);

  return (
    <div className="pg-cq grid gap-4 lg:grid-cols-12">
      <div className="pg-surface pg-panel-contain rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5 lg:col-span-7">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Activity className="h-4 w-4 text-[var(--pg-ok)]" strokeWidth={1.5} aria-hidden="true" />
            <h2 className="text-sm font-medium text-[var(--pg-text)]">
              {monitors.length > 0 ? "Live latency & 24h uptime" : "Telemetry preview"}
            </h2>
          </div>

          {monitors.length > 0 ? (
            <select
              aria-label="Select monitor for live graph"
              value={targetId}
              onChange={(e) => setSelectedId(e.target.value)}
              className="min-h-8 max-w-[220px] rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-2.5 text-xs text-[var(--pg-text)]"
            >
              {monitors.map((m) => (
                <option key={m.id} value={m.id}>{m.name}</option>
              ))}
            </select>
          ) : (
            <span className="rounded-md border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5 text-xs text-[var(--pg-text-muted)]">
              Sample preview
            </span>
          )}
        </div>

        <LiveTelemetryChart
          points={livePoints.length > 0 ? livePoints : monitors.length === 0 ? SAMPLE_PREVIEW : []}
          uptimeBuckets={uptimeBuckets}
          compareBaselineMs={livePoints.length > 1 ? Math.round(livePoints.reduce((a, b) => a + b.latencyMs, 0) / livePoints.length) : undefined}
          subtitle={
            activeMonitor
              ? `${activeMonitor.httpMethod} ${activeMonitor.targetUrl}`
              : "Add your first endpoint to replace this sample curve with real checks"
          }
        />
      </div>

      <div className="pg-surface pg-panel-contain flex flex-col justify-between rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5 lg:col-span-5">
        <div className="space-y-3">
          <div className="flex items-center justify-between gap-2">
            <h2 className="text-sm font-medium text-[var(--pg-text)]">Incident &amp; drift timeline</h2>
            <Link to="/incidents" className="text-xs font-medium text-[var(--pg-accent)] hover:underline">
              View all
            </Link>
          </div>

          {recentIncidents.length === 0 ? (
            <div className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-bg)] p-4 text-xs text-[var(--pg-text-secondary)] space-y-2">
              <div className="flex items-center gap-2 font-medium text-[var(--pg-ok)]">
                <CheckCircle2 className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
                <span>All JSON contracts &amp; checks healthy</span>
              </div>
              <p className="leading-relaxed">
                No silent schema breaks or downtime alerts right now. Want to see how PulseGuard catches a broken JSON field in 60 seconds?
              </p>
            </div>
          ) : (
            <ul className="divide-y divide-[var(--pg-hairline)] rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-bg)]">
              {recentIncidents.slice(0, 3).map((inc) => (
                <li key={inc.id} className="p-3">
                  <Link to={`/incidents/${inc.id}`} className="block space-y-1 hover:opacity-90">
                    <div className="flex items-center justify-between gap-2">
                      <span className="truncate text-xs font-medium text-[var(--pg-text)]">
                        {inc.monitorName || "Monitor incident"}
                      </span>
                      <SeverityBadge severity={inc.severity} />
                    </div>
                    <p className="line-clamp-2 text-xs text-[var(--pg-text-secondary)]">{inc.summary}</p>
                    <p className="tabular-nums font-mono text-xs text-[var(--pg-text-muted)]">
                      {inc.kind === "SCHEMA_DRIFT" ? "Schema drift" : inc.kind === "SSL_EXPIRY" ? "TLS expiry" : "Downtime"} · {inc.status.toLowerCase()}
                    </p>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-[var(--pg-hairline)] pt-3 text-xs">
          <span className="inline-flex items-center gap-1.5 text-[var(--pg-text-muted)]">
            <AlertTriangle className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            <span>Zero-PII AST contract checks</span>
          </span>
          <Link to="/chaos" className="inline-flex items-center gap-1 font-medium text-[var(--pg-accent)] hover:underline">
            <FlaskConical className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            <span>Simulate fault</span>
            <ArrowRight className="h-3 w-3" strokeWidth={1.5} aria-hidden="true" />
          </Link>
        </div>
      </div>
    </div>
  );
}
