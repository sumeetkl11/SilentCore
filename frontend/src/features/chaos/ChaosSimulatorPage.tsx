import { useEffect, useRef, useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { AlertCircle, Check, Copy, FlaskConical } from "lucide-react";
import { queryKeys } from "../../shared/api/queryKeys";
import { useUiStore } from "../../shared/store/uiStore";
import { useIncidents } from "../incidents/useIncidents";
import { useCheckNow, useCreateMonitor, useMonitorChecks, useMonitorDetail, useMonitorsList } from "../monitors/useMonitors";
import { ChaosPayloadPreview } from "./ChaosPayloadPreview";
import { ChaosWalkthroughStepper } from "./ChaosWalkthroughStepper";
import { CHAOS_MODES, useChaosState, useUpdateChaosMode } from "./useChaos";

const normalizeUrl = (url: string) => url.trim().replace(/\/+$/, "");

export function ChaosSimulatorPage() {
  const [copied, setCopied] = useState(false);
  const [nonLearningIds, setNonLearningIds] = useState<number[]>([]);
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);
  const { data: state, isLoading, isError, error, refetch } = useChaosState();
  const updateMode = useUpdateChaosMode();
  const monitorsQuery = useMonitorsList();
  const createMonitor = useCreateMonitor();
  const checkNow = useCheckNow();
  const prevHitsRef = useRef<number | null>(null);

  const normalizedTarget = state?.targetEndpointUrl ? normalizeUrl(state.targetEndpointUrl) : "";
  const linkedMonitor = normalizedTarget
    ? (monitorsQuery.data ?? []).find((m) => normalizeUrl(m.targetUrl) === normalizedTarget)
    : undefined;

  const detailQuery = useMonitorDetail(linkedMonitor?.id ?? "");
  const checksQuery = useMonitorChecks(linkedMonitor?.id ?? "");
  const openIncidentsQuery = useIncidents({ status: "OPEN" });

  useEffect(() => {
    if (!state) return;
    if (prevHitsRef.current !== null && state.totalHits > prevHitsRef.current) {
      void queryClient.invalidateQueries({ queryKey: queryKeys.monitors.all });
      void queryClient.invalidateQueries({ queryKey: queryKeys.incidents.all });
    }
    prevHitsRef.current = state.totalHits;
  }, [state, queryClient]);

  if (isLoading) {
    return <div className="rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6 text-sm text-[var(--pg-text-secondary)]">Loading Chaos Simulator state...</div>;
  }

  if (isError || !state) {
    return (
      <div role="alert" className="flex items-center justify-between gap-4 rounded-xl border border-red-500/35 bg-red-500/10 p-4 text-sm text-[var(--pg-danger)]">
        <span className="flex items-center gap-2">
          <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
          {error instanceof Error ? error.message : "Failed to load Chaos Simulator state."}
        </span>
        <button type="button" onClick={() => void refetch()} className="min-h-8 rounded-lg border border-red-500/40 px-3 text-xs font-medium">Retry</button>
      </div>
    );
  }

  const baselineLocked = Boolean(detailQuery.data?.activeBaseline?.active);
  const nonLearningSet = new Set(nonLearningIds);
  const learningChecks = (checksQuery.data ?? []).filter(
    (c) => (c.outcome === "SUCCESS" || c.outcome === "DEGRADED_LATENCY") && !nonLearningSet.has(c.id),
  ).length;
  const baselineSamples = baselineLocked ? (detailQuery.data?.activeBaseline?.sampleCount ?? 5) : Math.min(4, learningChecks);
  const openIncident = linkedMonitor ? (openIncidentsQuery.data ?? []).find((inc) => inc.monitorId === linkedMonitor.id) : undefined;

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(state.targetEndpointUrl);
      setCopied(true);
      pushToast("success", "Chaos target URL copied.");
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      pushToast("error", "Clipboard write failed. Copy the URL manually.");
    }
  };

  const handleCreateChaosMonitor = async () => {
    try {
      await createMonitor.mutateAsync({
        name: "Chaos Target Studio", targetUrl: state.targetEndpointUrl, httpMethod: "GET",
        presetMode: "STANDARD", intervalSeconds: 60, degradedLatencyMs: 1500, timeoutMs: 8000, driftDetectionEnabled: true,
      });
    } catch (err) {
      pushToast("error", err instanceof Error ? err.message : "Failed to create Chaos monitor.");
    }
  };

  const handleCheckNow = async () => {
    if (!linkedMonitor) return;
    try {
      const result = await checkNow.mutateAsync(linkedMonitor.id);
      const status = result.checkResult.statusCode;
      if (!baselineLocked && result.driftSeverity === "NONE" && status !== null && status >= 200 && status < 300) {
        setNonLearningIds((prev) => (prev.includes(result.checkResult.id) ? prev : [...prev, result.checkResult.id]));
      }
      void queryClient.invalidateQueries({ queryKey: queryKeys.chaos.state });
      void queryClient.invalidateQueries({ queryKey: queryKeys.incidents.all });
    } catch { /* Surfaced via useCheckNow onError toast */ }
  };

  return (
    <div className="pg-enter space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-xl font-medium tracking-tight text-[var(--pg-text)]">Chaos Simulator</h1>
          <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
            Inject live faults on your isolated target endpoint to test downtime and silent schema drift detection.
          </p>
        </div>
        <span className="tabular-nums inline-flex items-center gap-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-3 py-1.5 text-xs text-[var(--pg-text-secondary)]">
          <FlaskConical className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
          <span>Active:</span>
          <strong className="font-mono font-medium text-[var(--pg-text)]">{state.mode}</strong>
        </span>
      </div>

      <ChaosWalkthroughStepper
        linkedMonitor={linkedMonitor} monitorsLoading={monitorsQuery.isLoading}
        baselineSamples={baselineSamples} baselineLocked={baselineLocked}
        currentMode={state.mode} openIncident={openIncident} creating={createMonitor.isPending}
        checking={checkNow.isPending} switchingMode={updateMode.isPending}
        onCreateMonitor={() => void handleCreateChaosMonitor()} onCheckNow={() => void handleCheckNow()}
        onSwitchMode={(mode) => updateMode.mutate(mode)}
      />

      <ChaosPayloadPreview
        state={state} linkedMonitor={linkedMonitor} baselineSamples={baselineSamples}
        baselineLocked={baselineLocked} openIncident={openIncident} switchingMode={updateMode.isPending}
        onResetHealthy={() => updateMode.mutate("HEALTHY_JSON")}
      />

      <section className="pg-surface space-y-2 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-sm font-medium text-[var(--pg-text)]">Target endpoint URL</h2>
            <p className="text-xs text-[var(--pg-text-secondary)]">Personal per-user Chaos URL for live behavior transitions.</p>
          </div>
          <span className="tabular-nums text-xs text-[var(--pg-text-muted)]">Updated {new Date(state.updatedAt).toLocaleTimeString()}</span>
        </div>
        <div className="flex flex-wrap items-center gap-2 pt-1">
          <code className="min-w-0 flex-1 overflow-x-auto rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 py-2 font-mono text-xs text-[var(--pg-text)]">{state.targetEndpointUrl}</code>
          <button type="button" onClick={() => void handleCopy()} className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm font-medium text-[var(--pg-text)] hover:border-[var(--pg-border-strong)]">
            {copied ? <Check className="h-4 w-4 text-[var(--pg-ok)]" strokeWidth={1.5} aria-hidden="true" /> : <Copy className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />}
            <span>{copied ? "Copied" : "Copy URL"}</span>
          </button>
        </div>
      </section>

      <fieldset disabled={updateMode.isPending} className="space-y-3">
        <legend className="text-sm font-medium text-[var(--pg-text)]">Select fault mode</legend>
        <div role="radiogroup" aria-label="Chaos fault mode" className="grid grid-cols-1 gap-3 md:grid-cols-2 lg:grid-cols-3">
          {CHAOS_MODES.map((item) => {
            const selected = state.mode === item.mode;
            return (
              <button
                key={item.mode} type="button" role="radio" aria-checked={selected}
                onClick={() => { if (!selected) updateMode.mutate(item.mode); }}
                className={`pg-surface flex flex-col items-start gap-2 rounded-xl border p-4 text-left transition-colors duration-150 disabled:opacity-60 ${
                  selected ? "border-[var(--pg-accent)] bg-[var(--pg-raised)]" : "border-[var(--pg-hairline)] bg-[var(--pg-card)] hover:border-[var(--pg-border-strong)]"
                }`}
              >
                <div className="flex w-full items-center justify-between gap-2">
                  <span className="text-sm font-medium text-[var(--pg-text)]">{item.label}</span>
                  <span className="rounded-md border border-[var(--pg-hairline)] bg-[var(--pg-bg)] px-2 py-0.5 text-[11px] font-medium text-[var(--pg-text-secondary)]">{item.impact}</span>
                </div>
                <code className="font-mono text-xs text-[var(--pg-accent)]">{item.mode}</code>
                <p className="text-xs leading-relaxed text-[var(--pg-text-secondary)]">{item.description}</p>
              </button>
            );
          })}
        </div>
      </fieldset>
    </div>
  );
}
