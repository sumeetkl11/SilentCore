import { Activity, AlertTriangle, ArrowRight, RotateCcw } from "lucide-react";
import { Link } from "react-router";
import type { ChaosMode, ChaosStateDto, IncidentSummaryDto, MonitorSummaryDto } from "../../shared/api/types";

export interface ChaosPayloadPreviewProps {
  state: ChaosStateDto;
  linkedMonitor: MonitorSummaryDto | undefined;
  baselineSamples: number;
  baselineLocked: boolean;
  openIncident: IncidentSummaryDto | undefined;
  switchingMode: boolean;
  onResetHealthy: () => void;
}

const FAULT_SUMMARIES: Record<ChaosMode, string> = {
  HEALTHY_JSON: "Returning HTTP 200 JSON matching the expected order & payment contract.",
  HTTP_500: "Returning HTTP 500 CHAOS_INJECTED_HTTP_500. Three consecutive failed checks open a CONFIRMED_DOWN incident.",
  LATENCY_3S: "Delaying responses by 3,000 ms before returning HTTP 200 JSON (degraded > 1,500 ms; 3 consecutive checks open CONFIRMED_DOWN).",
  SCHEMA_BREAK_MISSING_FIELD: "Omitted required field $.data.tracking_id from HTTP 200 JSON. Triggers BREAKING schema drift.",
  SCHEMA_BREAK_TYPE_FLIP: "Flipped $.data.amount_cents from integer to string. Triggers BREAKING schema drift.",
  NON_JSON_HTML: "Returning HTTP 200 text/html error page instead of application/json. Triggers silent failure drift.",
};

const pillCls = "rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 py-2 text-xs";

export function ChaosPayloadPreview({
  state, linkedMonitor, baselineSamples, baselineLocked, openIncident, switchingMode, onResetHealthy,
}: ChaosPayloadPreviewProps) {
  const isFault = state.mode !== "HEALTHY_JSON";
  const bannerTone = state.mode === "LATENCY_3S"
    ? "border-amber-500/35 bg-amber-500/10 text-[var(--pg-warn)]"
    : "border-red-500/40 bg-red-500/10 text-[var(--pg-danger)]";

  const expectedLines = state.expectedJsonPreview.split("\n");
  const activeLines = state.activeResponsePreview.split("\n");
  const expectedSet = new Set(expectedLines);
  const activeSet = new Set(activeLines);
  const preCls = "max-h-52 overflow-auto rounded-lg border p-3 font-mono text-xs leading-relaxed text-[var(--pg-text)]";
  const pipeline = [
    { label: "Chaos Target", value: state.mode },
    { label: "Check", value: state.lastStatusCode !== null ? `HTTP ${state.lastStatusCode}` : linkedMonitor?.healthState ?? "Idle" },
    { label: "Drift Engine", value: baselineLocked ? "Baseline Active" : `${baselineSamples}/5 Learning` },
    { label: "Incident", value: openIncident ? `OPEN (${openIncident.kind})` : "None" },
  ];

  return (
    <section aria-label="Live telemetry and payload preview" className="pg-surface space-y-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      {isFault ? (
        <div role="alert" className={`flex flex-wrap items-center justify-between gap-3 rounded-xl border px-4 py-3 text-xs ${bannerTone}`}>
          <div className="flex min-w-0 flex-1 items-start gap-2.5">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            <div className="space-y-0.5">
              <p className="font-medium">Active fault: {state.mode}</p>
              <p className="text-[var(--pg-text-secondary)]">{FAULT_SUMMARIES[state.mode]}</p>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {openIncident ? (
              <Link to={`/incidents/${openIncident.id}`} className="inline-flex min-h-8 items-center rounded-lg bg-[var(--pg-accent)] px-3 text-xs font-medium text-[var(--pg-accent-ink)] hover:opacity-90">
                Open Incident
              </Link>
            ) : null}
            <button type="button" disabled={switchingMode} onClick={onResetHealthy} className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-3 text-xs font-medium text-[var(--pg-text)] hover:border-[var(--pg-accent)] disabled:opacity-50">
              <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
              <span>Reset to Healthy</span>
            </button>
          </div>
        </div>
      ) : null}

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2 text-sm font-medium text-[var(--pg-text)]">
          <Activity className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
          <span>Live Pipeline &amp; Telemetry</span>
        </div>
        <div className="tabular-nums flex flex-wrap items-center gap-2 text-xs text-[var(--pg-text-secondary)]">
          <span className={pillCls}>Hits: <strong className="text-[var(--pg-text)]">{state.totalHits}</strong></span>
          <span className={pillCls}>HTTP: <strong className="text-[var(--pg-text)]">{state.lastStatusCode ?? "—"}</strong></span>
          <span className={pillCls}>Latency: <strong className="text-[var(--pg-text)]">{state.lastLatencyMs !== null ? `${state.lastLatencyMs} ms` : "—"}</strong></span>
          <span className={pillCls}>Last hit: <strong className="text-[var(--pg-text)]">{state.lastHitAt ? new Date(state.lastHitAt).toLocaleTimeString() : "Never"}</strong></span>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        {pipeline.map((node, idx) => (
          <div key={node.label} className="flex items-center gap-2">
            <div className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 py-1.5">
              <div className="text-[10px] uppercase tracking-wider text-[var(--pg-text-muted)]">{node.label}</div>
              <div className="font-mono text-xs text-[var(--pg-text)]">{node.value}</div>
            </div>
            {idx < pipeline.length - 1 ? <ArrowRight className="h-3.5 w-3.5 text-[var(--pg-text-muted)]" strokeWidth={1.5} aria-hidden="true" /> : null}
          </div>
        ))}
      </div>

      <div className="grid grid-cols-1 gap-3 lg:grid-cols-2">
        <div className="min-w-0 space-y-1.5">
          <div className="flex items-center justify-between text-xs">
            <span className="font-medium text-[var(--pg-text-secondary)]">Expected Healthy JSON</span>
            <span className="font-mono text-[var(--pg-ok)]">200 application/json</span>
          </div>
          <pre className={`${preCls} border-[var(--pg-hairline)] bg-[var(--pg-bg)]`}>
            {expectedLines.map((line, i) => (
              <div key={i} className={isFault && !activeSet.has(line) ? "rounded bg-amber-500/15 px-1 text-[var(--pg-warn)]" : undefined}>{line || " "}</div>
            ))}
          </pre>
        </div>

        <div className="min-w-0 space-y-1.5">
          <div className="flex items-center justify-between text-xs">
            <span className="font-medium text-[var(--pg-text-secondary)]">Active Target Response</span>
            <span className={`font-mono ${isFault ? "text-[var(--pg-danger)]" : "text-[var(--pg-ok)]"}`}>{state.mode}</span>
          </div>
          <pre className={`${preCls} ${isFault ? "border-red-500/40 bg-red-500/5" : "border-[var(--pg-hairline)] bg-[var(--pg-bg)]"}`}>
            {activeLines.map((line, i) => (
              <div key={i} className={isFault && !expectedSet.has(line) ? "rounded bg-red-500/15 px-1 text-[var(--pg-danger)]" : undefined}>{line || " "}</div>
            ))}
          </pre>
        </div>
      </div>
    </section>
  );
}
