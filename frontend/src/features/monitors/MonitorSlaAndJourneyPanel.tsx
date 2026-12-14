import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus, Route, Shield, Trash2 } from "lucide-react";
import { apiRequest } from "../../shared/api/apiClient";
import type { JourneyStepDto, SlaReportDto } from "../../shared/api/waveDTypes";
import { useUiStore } from "../../shared/store/uiStore";

interface Props {
  monitorId: string;
  sslDaysRemaining: number | null;
  sslIssuer?: string | null;
  sslExpiresAt?: string | null;
  initialSteps?: JourneyStepDto[];
}

export function MonitorSlaAndJourneyPanel({ monitorId, sslDaysRemaining, sslIssuer, sslExpiresAt, initialSteps = [] }: Props) {
  const [days, setDays] = useState<7 | 30 | 90>(7);
  const [steps, setSteps] = useState<JourneyStepDto[]>(initialSteps);
  const qc = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  const slaQuery = useQuery({
    queryKey: ["monitor-sla", monitorId, days],
    queryFn: () => apiRequest<SlaReportDto>(`/api/v1/monitors/${monitorId}/sla?days=${days}`),
  });

  const saveJourney = useMutation({
    mutationFn: (next: JourneyStepDto[]) =>
      apiRequest(`/api/v1/monitors/${monitorId}/journey`, { method: "PUT", body: JSON.stringify(next) }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ["monitor-detail", monitorId] });
      pushToast("success", "Chained journey steps saved");
    },
    onError: (e) => pushToast("error", e instanceof Error ? e.message : "Failed to save journey steps"),
  });

  const sla = slaQuery.data;
  const sslStage = sslDaysRemaining == null ? "Unknown" : sslDaysRemaining <= 7 ? "CRITICAL (<=7d)" : sslDaysRemaining <= 14 ? "WARNING (<=14d)" : sslDaysRemaining <= 30 ? "INFO (<=30d)" : "Healthy (>30d)";

  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <div className="pg-surface space-y-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-base font-medium">SLA & TLS Analytics</h2>
          <div className="flex gap-1">
            {([7, 30, 90] as const).map((w) => (
              <button
                key={w}
                type="button"
                onClick={() => setDays(w)}
                className={`rounded-md border px-2.5 py-1 text-xs font-medium ${days === w ? "border-[var(--pg-accent)] bg-[var(--pg-raised)]" : "border-[var(--pg-hairline)] text-[var(--pg-text-muted)]"}`}
              >
                {w}d
              </button>
            ))}
          </div>
        </div>
        {sla ? (
          <div className="grid grid-cols-2 gap-3 text-xs sm:grid-cols-4">
            <div className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-2.5"><p className="text-[var(--pg-text-muted)]">SLA Uptime</p><p className="tabular-nums text-sm font-medium text-[var(--pg-ok)]">{sla.uptimePercent.toFixed(2)}%</p></div>
            <div className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-2.5"><p className="text-[var(--pg-text-muted)]">Avg p95</p><p className="tabular-nums text-sm font-medium">{sla.avgP95LatencyMs} ms</p></div>
            <div className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-2.5"><p className="text-[var(--pg-text-muted)]">Max p95</p><p className="tabular-nums text-sm font-medium">{sla.maxP95LatencyMs} ms</p></div>
            <div className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-2.5"><p className="text-[var(--pg-text-muted)]">Incidents</p><p className="tabular-nums text-sm font-medium">{sla.incidentCount}</p></div>
          </div>
        ) : <p className="text-xs text-[var(--pg-text-muted)]">Loading SLA window...</p>}

        <div className="space-y-1 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-3 text-xs">
          <div className="flex items-center gap-1.5 font-medium"><Shield className="h-3.5 w-3.5 text-[var(--pg-accent)]" /><span>TLS Stage: {sslStage}</span></div>
          {sslIssuer ? <p className="truncate text-[var(--pg-text-secondary)]">Issuer: {sslIssuer}</p> : null}
          {sslExpiresAt ? <p className="text-[var(--pg-text-muted)]">Expires: {new Date(sslExpiresAt).toLocaleDateString()}</p> : null}
        </div>
      </div>

      <div className="pg-surface space-y-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2"><Route className="h-4 w-4 text-[var(--pg-accent)]" /><h2 className="text-base font-medium">Chained User-Journey Steps</h2></div>
          {steps.length < 5 ? (
            <button type="button" onClick={() => setSteps([...steps, { name: `Step ${steps.length + 1}`, targetUrl: "", httpMethod: "GET", expectedStatus: 200 }])} className="inline-flex min-h-8 items-center gap-1 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2.5 text-xs">
              <Plus className="h-3.5 w-3.5" /> Add step
            </button>
          ) : null}
        </div>
        <p className="text-xs text-[var(--pg-text-secondary)]">Optional sequential SSRF-checked URLs probed after the primary check succeeds (max 5).</p>
        <div className="space-y-2">
          {steps.map((s, idx) => (
            <div key={idx} className="grid grid-cols-1 gap-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-2.5 sm:grid-cols-12">
              <input value={s.name} onChange={(e) => setSteps(steps.map((it, i) => (i === idx ? { ...it, name: e.target.value } : it)))} placeholder="Name" className="rounded border border-[var(--pg-hairline)] bg-[var(--pg-bg)] px-2 py-1 text-xs sm:col-span-3" />
              <select value={s.httpMethod} onChange={(e) => setSteps(steps.map((it, i) => (i === idx ? { ...it, httpMethod: e.target.value as "GET" | "POST" } : it)))} className="rounded border border-[var(--pg-hairline)] bg-[var(--pg-bg)] px-2 py-1 text-xs sm:col-span-2">
                <option value="GET">GET</option><option value="POST">POST</option>
              </select>
              <input value={s.targetUrl} onChange={(e) => setSteps(steps.map((it, i) => (i === idx ? { ...it, targetUrl: e.target.value } : it)))} placeholder="https://api.example.com/step" className="rounded border border-[var(--pg-hairline)] bg-[var(--pg-bg)] px-2 py-1 font-mono text-xs sm:col-span-5" />
              <input type="number" value={s.expectedStatus ?? 200} onChange={(e) => setSteps(steps.map((it, i) => (i === idx ? { ...it, expectedStatus: Number(e.target.value) || 200 } : it)))} className="rounded border border-[var(--pg-hairline)] bg-[var(--pg-bg)] px-2 py-1 text-xs sm:col-span-1" />
              <button type="button" onClick={() => setSteps(steps.filter((_, i) => i !== idx))} aria-label="Remove step" className="flex items-center justify-center text-[var(--pg-danger)] sm:col-span-1"><Trash2 className="h-3.5 w-3.5" /></button>
            </div>
          ))}
        </div>
        <button type="button" disabled={saveJourney.isPending} onClick={() => saveJourney.mutate(steps)} className="min-h-8 rounded-lg bg-[var(--pg-accent)] px-3.5 text-xs font-medium text-[var(--pg-accent-ink)] disabled:opacity-50">
          {saveJourney.isPending ? "Saving..." : "Save Journey Steps"}
        </button>
      </div>
    </div>
  );
}
