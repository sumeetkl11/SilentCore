import { ArrowUpRight, CheckCircle2, Flame, Play, Plus } from "lucide-react";
import { Link } from "react-router";
import type { ChaosMode, IncidentSummaryDto, MonitorSummaryDto } from "../../shared/api/types";
import { StatusBadge } from "../../shared/ui/StatusBadge";

export interface ChaosWalkthroughStepperProps {
  linkedMonitor: MonitorSummaryDto | undefined;
  monitorsLoading: boolean;
  baselineSamples: number;
  baselineLocked: boolean;
  currentMode: ChaosMode;
  openIncident: IncidentSummaryDto | undefined;
  creating: boolean;
  checking: boolean;
  switchingMode: boolean;
  onCreateMonitor: () => void;
  onCheckNow: () => void;
  onSwitchMode: (mode: ChaosMode) => void;
}

const cardStyle = (done: boolean, active: boolean) =>
  `flex flex-col justify-between gap-3 rounded-xl border p-4 transition-colors ${
    done
      ? "border-emerald-500/35 bg-emerald-500/5"
      : active
        ? "border-[var(--pg-accent)] bg-[var(--pg-raised)]"
        : "border-[var(--pg-hairline)] bg-[var(--pg-card)] opacity-85"
  }`;

const btnPrimary =
  "inline-flex min-h-9 items-center justify-center gap-1.5 rounded-lg bg-[var(--pg-accent)] px-3 text-xs font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50";

export function ChaosWalkthroughStepper({
  linkedMonitor, monitorsLoading, baselineSamples, baselineLocked, currentMode, openIncident,
  creating, checking, switchingMode, onCreateMonitor, onCheckNow, onSwitchMode,
}: ChaosWalkthroughStepperProps) {
  const step1Done = Boolean(linkedMonitor);
  const step2Done = step1Done && baselineLocked;
  const step3Done = Boolean(openIncident);
  const progressPct = Math.min(100, Math.round((baselineSamples / 5) * 100));
  const downtimeMode = currentMode === "HTTP_500" || currentMode === "LATENCY_3S";
  const needsBaselineFirst = !step2Done && !downtimeMode;

  return (
    <section aria-label="Chaos Studio 3-step walkthrough" className="pg-surface space-y-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="text-sm font-medium text-[var(--pg-text)]">Guided 3-Step Chaos Studio</h2>
          <p className="text-xs text-[var(--pg-text-secondary)]">
            Verify live uptime checks, N=5 schema baseline learning, and incident detection end-to-end.
          </p>
        </div>
        {linkedMonitor ? (
          <Link to={`/monitors/${linkedMonitor.id}`} className="inline-flex items-center gap-1 text-xs font-medium text-[var(--pg-accent)] hover:underline">
            <span>{linkedMonitor.name}</span>
            <ArrowUpRight className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
          </Link>
        ) : null}
      </div>

      <div className="grid grid-cols-1 gap-3 lg:grid-cols-3">
        <div className={cardStyle(step1Done, !step1Done)}>
          <div className="space-y-1.5">
            <div className="flex items-center justify-between gap-2">
              <span className="text-xs font-medium text-[var(--pg-text-muted)]">Step 1</span>
              {step1Done ? <CheckCircle2 className="h-4 w-4 text-[var(--pg-ok)]" strokeWidth={1.5} aria-hidden="true" /> : null}
            </div>
            <h3 className="text-sm font-medium text-[var(--pg-text)]">Create Chaos Monitor</h3>
            <p className="text-xs text-[var(--pg-text-secondary)]">
              {linkedMonitor ? "Linked to your isolated Chaos target URL." : "1-click monitor pointing at your personal Chaos URL."}
            </p>
          </div>
          {linkedMonitor ? (
            <div className="flex items-center justify-between gap-2 pt-1">
              <StatusBadge state={linkedMonitor.healthState} />
              <Link to={`/monitors/${linkedMonitor.id}`} className="text-xs font-medium text-[var(--pg-accent)] hover:underline">Details</Link>
            </div>
          ) : (
            <button type="button" disabled={monitorsLoading || creating} onClick={onCreateMonitor} className={btnPrimary}>
              <Plus className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
              <span>{monitorsLoading ? "Checking..." : creating ? "Creating..." : "Create Chaos Monitor"}</span>
            </button>
          )}
        </div>

        <div className={cardStyle(step2Done, step1Done && !step2Done)}>
          <div className="space-y-1.5">
            <div className="flex items-center justify-between gap-2">
              <span className="tabular-nums text-xs font-medium text-[var(--pg-text-muted)]">Step 2 · {baselineSamples}/5</span>
              {step2Done ? <CheckCircle2 className="h-4 w-4 text-[var(--pg-ok)]" strokeWidth={1.5} aria-hidden="true" /> : null}
            </div>
            <h3 className="text-sm font-medium text-[var(--pg-text)]">Lock Baseline ({baselineSamples}/5)</h3>
            <div className="h-1.5 w-full overflow-hidden rounded-full bg-[var(--pg-bg)]">
              <div className="h-full bg-[var(--pg-accent)] transition-all" style={{ width: `${progressPct}%` }} />
            </div>
            <p className="text-xs text-[var(--pg-text-secondary)]">
              {step2Done ? "Active JSON baseline locked." : currentMode !== "HEALTHY_JSON" ? "Switch to HEALTHY_JSON to learn baseline." : "Run 5 healthy probes to lock the JSON contract."}
            </p>
          </div>
          <button type="button" disabled={!linkedMonitor || checking || (!step2Done && currentMode !== "HEALTHY_JSON")} onClick={onCheckNow} className={btnPrimary}>
            <Play className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            <span>{checking ? "Running check..." : "Run Check Now"}</span>
          </button>
        </div>

        <div className={cardStyle(step3Done, step2Done && !step3Done)}>
          <div className="space-y-1.5">
            <div className="flex items-center justify-between gap-2">
              <span className="text-xs font-medium text-[var(--pg-text-muted)]">Step 3</span>
              {step3Done ? <CheckCircle2 className="h-4 w-4 text-[var(--pg-ok)]" strokeWidth={1.5} aria-hidden="true" /> : null}
            </div>
            <h3 className="text-sm font-medium text-[var(--pg-text)]">Inject Fault &amp; Open Incident</h3>
            <p className="text-xs text-[var(--pg-text-secondary)]">
              {openIncident ? openIncident.summary : downtimeMode ? `Probing ${linkedMonitor?.consecutiveFailures ?? 0}/3 consecutive failures to confirm incident.` : "Inject a fault mode below and probe once after baseline lock."}
            </p>
          </div>
          {openIncident ? (
            <Link to={`/incidents/${openIncident.id}`} className={btnPrimary}>
              <span>Inspect Open Incident</span>
              <ArrowUpRight className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            </Link>
          ) : currentMode === "HEALTHY_JSON" ? (
            <button type="button" disabled={!step2Done || switchingMode} onClick={() => onSwitchMode("SCHEMA_BREAK_MISSING_FIELD")} className={btnPrimary}>
              <Flame className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
              <span>{switchingMode ? "Switching..." : "Inject Schema Break"}</span>
            </button>
          ) : (
            <button type="button" disabled={!linkedMonitor || checking || needsBaselineFirst} onClick={onCheckNow} className={btnPrimary}>
              <Play className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
              <span>{needsBaselineFirst ? "Lock Baseline First" : checking ? "Probing fault..." : "Probe Active Fault"}</span>
            </button>
          )}
        </div>
      </div>
    </section>
  );
}
