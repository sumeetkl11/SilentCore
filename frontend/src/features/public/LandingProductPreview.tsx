import { LiveTelemetryChart, type TelemetryPoint } from "../../shared/ui/LiveTelemetryChart";

const PREVIEW_POINTS: TelemetryPoint[] = [
  { label: "17:10", latencyMs: 142, ok: true },
  { label: "17:20", latencyMs: 136, ok: true },
  { label: "17:30", latencyMs: 151, ok: true },
  { label: "17:40", latencyMs: 139, ok: true },
  { label: "17:50", latencyMs: 148, ok: true },
  { label: "Now", latencyMs: 134, ok: true },
];

export function LandingProductPreview() {
  return (
    <div className="pg-surface space-y-4 rounded-2xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--pg-hairline)] pb-3 text-xs">
        <div className="flex items-center gap-2 font-medium text-[var(--pg-text)]">
          <span className="h-2.5 w-2.5 rounded-full bg-[var(--pg-ok)]" aria-hidden="true" />
          <span>Chef Craft Stack · 2 of 2 endpoints awake</span>
        </div>
        <span className="font-mono text-[var(--pg-ok)]">10m Keep-Alive</span>
      </div>

      <LiveTelemetryChart
        points={PREVIEW_POINTS}
        p95TargetMs={190}
        compareBaselineMs={140}
        subtitle="GET https://api.example.com/health · zero-PII checks"
      />

      <div className="rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-bg)] p-3.5 text-xs space-y-2">
        <div className="flex items-center justify-between gap-2">
          <span className="font-medium text-[var(--pg-text)]">Silent schema drift caught (HTTP 200 OK)</span>
          <span className="rounded border border-amber-500/35 bg-amber-500/10 px-2 py-0.5 font-mono text-[var(--pg-warn)]">
            Breaking
          </span>
        </div>
        <div className="font-mono space-y-0.5">
          <div className="text-[var(--pg-danger)]">- $.data.tracking_id (required string removed)</div>
          <div className="text-[var(--pg-ok)]">+ $.data.trackingId (unexpected field added)</div>
        </div>
      </div>
    </div>
  );
}
