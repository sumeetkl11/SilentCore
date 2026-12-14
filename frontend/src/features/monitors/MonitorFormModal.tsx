import { useEffect, useId, useRef, useState, type FormEvent } from "react";
import { AlertCircle, X, Zap } from "lucide-react";
import { ApiError } from "../../shared/api/apiClient";
import type { CreateMonitorRequest, HttpMethod, MonitorDetailDto, PresetMode } from "../../shared/api/types";
import {
  buildBatchPayload, createDefaultStackRows, INPUT_CLS, MonitorHeadersField,
  MonitorModeSwitcher, MonitorStackFields, type FormMode, type HeaderPair, type StackEndpointDraft,
} from "./MonitorStackFields";
import { useCreateMonitor, useCreateMonitorBatch, useUpdateMonitor } from "./useMonitors";

export interface MonitorFormModalProps { open: boolean; monitor?: MonitorDetailDto | null; onClose: () => void; }

type FormDraft = {
  name: string; targetUrl: string; httpMethod: HttpMethod; requestBody: string;
  presetMode: PresetMode; intervalSeconds: string; degradedLatencyMs: string;
  timeoutMs: string; driftDetectionEnabled: boolean; rotateHeaders: boolean;
};

const initDraft = (m?: MonitorDetailDto | null): FormDraft => ({
  name: m?.name ?? "", targetUrl: m?.targetUrl ?? "", httpMethod: m?.httpMethod ?? "GET",
  requestBody: m?.requestBody ?? "", presetMode: m?.presetMode ?? "STANDARD",
  intervalSeconds: String(m?.intervalSeconds ?? 60), degradedLatencyMs: String(m?.degradedLatencyMs ?? 1500),
  timeoutMs: String(m?.timeoutMs ?? 8000), driftDetectionEnabled: m?.driftDetectionEnabled ?? true,
  rotateHeaders: (m?.headerNamesPreview.length ?? 0) === 0,
});

export function MonitorFormModal({ open, monitor, onClose }: MonitorFormModalProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const createMutation = useCreateMonitor();
  const updateMutation = useUpdateMonitor();
  const batchMutation = useCreateMonitorBatch();
  const isEditing = Boolean(monitor);
  const busy = createMutation.isPending || updateMutation.isPending || batchMutation.isPending;
  const busyRef = useRef(busy);
  busyRef.current = busy;

  const [mode, setMode] = useState<FormMode>("single");
  const [form, setForm] = useState<FormDraft>(() => initDraft(monitor));
  const [headers, setHeaders] = useState<HeaderPair[]>([]);
  const [stackName, setStackName] = useState("");
  const [stackRows, setStackRows] = useState<StackEndpointDraft[]>(createDefaultStackRows);
  const patch = (p: Partial<FormDraft>) => setForm((s) => ({ ...s, ...p }));

  useEffect(() => {
    if (!open) return;
    createMutation.reset();
    updateMutation.reset();
    batchMutation.reset();
    setMode("single");
    setForm(initDraft(monitor));
    setHeaders([]);
    setStackName("");
    setStackRows(createDefaultStackRows());
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, monitor?.id]);

  useEffect(() => {
    const d = dialogRef.current;
    if (!d) return;
    if (open && !d.open) d.showModal();
    else if (!open && d.open) d.close();
  }, [open]);

  useEffect(() => {
    const d = dialogRef.current;
    if (!d || "closedBy" in HTMLDialogElement.prototype) return;
    const out = (e: PointerEvent) => { const r = d.getBoundingClientRect(); return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom; };
    let down = false;
    const onDown = (e: PointerEvent) => { down = !busyRef.current && out(e); };
    const onUp = (e: PointerEvent) => { if (!busyRef.current && down && out(e)) d.close(); };
    d.addEventListener("pointerdown", onDown);
    d.addEventListener("pointerup", onUp);
    return () => { d.removeEventListener("pointerdown", onDown); d.removeEventListener("pointerup", onUp); };
  }, []);

  const activeError = createMutation.error ?? updateMutation.error ?? batchMutation.error;
  const fieldErrors = activeError instanceof ApiError ? (activeError.fieldErrors ?? {}) : {};
  const isStackMode = !isEditing && mode === "stack";
  const switchMode = (next: FormMode) => { if (busy) return; createMutation.reset(); batchMutation.reset(); setMode(next); };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    const shared = {
      presetMode: form.presetMode,
      intervalSeconds: form.presetMode === "KEEP_ALIVE_10M" ? 600 : Number(form.intervalSeconds) || 60,
      degradedLatencyMs: Number(form.degradedLatencyMs) || 1500,
      timeoutMs: Number(form.timeoutMs) || 8000,
    };
    try {
      if (isStackMode) {
        await batchMutation.mutateAsync(buildBatchPayload(stackName, stackRows, shared));
      } else {
        const headerMap = Object.fromEntries(headers.filter((h) => h.key.trim()).map((h) => [h.key.trim(), h.value]));
        const base: CreateMonitorRequest = {
          ...shared, name: form.name.trim(), targetUrl: form.targetUrl.trim(), httpMethod: form.httpMethod,
          requestBody: form.httpMethod === "POST" && form.requestBody.trim() ? form.requestBody : null,
          driftDetectionEnabled: form.driftDetectionEnabled,
        };
        if (isEditing && monitor) {
          await updateMutation.mutateAsync({ id: monitor.id, payload: { ...base, ...(form.rotateHeaders ? { headers: headerMap } : {}) } });
        } else {
          await createMutation.mutateAsync({ ...base, ...(Object.keys(headerMap).length > 0 ? { headers: headerMap } : {}) });
        }
      }
      onClose();
    } catch { /* Surfaced via activeError banner */ }
  };

  return (
    <dialog ref={dialogRef} aria-labelledby={titleId} onCancel={(e) => { if (busy) e.preventDefault(); }} onClose={() => { if (dialogRef.current) dialogRef.current.returnValue = ""; if (open && !busyRef.current) onClose(); }} {...({ closedby: busy ? "none" : "any" } as Record<string, string>)} className="m-auto max-h-[90vh] w-[min(640px,calc(100vw-32px))] overflow-y-auto rounded-2xl border border-[var(--pg-border-strong)] bg-[var(--pg-card)] p-6 text-[var(--pg-text)] shadow-xl">
      <div className="mb-4 flex items-center justify-between gap-4">
        <h1 id={titleId} className="text-lg font-medium">{isEditing ? "Edit monitor" : "New monitor"}</h1>
        <button type="button" disabled={busy} onClick={onClose} aria-label="Close modal" className="rounded-lg p-1.5 text-[var(--pg-text-muted)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-text)]"><X className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" /></button>
      </div>

      {activeError ? (
        <div role="alert" className="mb-4 flex items-start gap-2 rounded-lg border border-red-500/35 bg-red-500/10 px-3 py-2.5 text-sm text-[var(--pg-danger)]">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" /><span>{activeError.message}</span>
        </div>
      ) : null}

      <form onSubmit={handleSubmit} className="space-y-4">
        {!isEditing ? <MonitorModeSwitcher mode={mode} onChange={switchMode} disabled={busy} /> : null}

        <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-3">
          <div>
            <p className="text-sm font-medium">Schedule preset</p>
            <p className="text-xs text-[var(--pg-text-secondary)]">Keep-Alive pings every 600s to prevent free-tier sleep.</p>
          </div>
          <div className="flex items-center gap-2">
            <button type="button" disabled={busy} aria-pressed={form.presetMode === "STANDARD"} onClick={() => patch({ presetMode: "STANDARD" })} className={`min-h-8 rounded-lg border px-3 text-xs font-medium disabled:opacity-50 ${form.presetMode === "STANDARD" ? "border-[var(--pg-accent)] bg-[var(--pg-card)] text-[var(--pg-accent)]" : "border-[var(--pg-hairline)] text-[var(--pg-text-secondary)]"}`}>Standard</button>
            <button type="button" disabled={busy} aria-pressed={form.presetMode === "KEEP_ALIVE_10M"} onClick={() => patch({ presetMode: "KEEP_ALIVE_10M", intervalSeconds: "600" })} className={`inline-flex min-h-8 items-center gap-1.5 rounded-lg border px-3 text-xs font-medium disabled:opacity-50 ${form.presetMode === "KEEP_ALIVE_10M" ? "border-[var(--pg-accent)] bg-[var(--pg-accent)] text-[var(--pg-accent-ink)]" : "border-[var(--pg-border-strong)] bg-[var(--pg-card)]"}`}>
              <Zap className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" /><span>10-Minute Keep-Alive</span>
            </button>
          </div>
        </div>

        {isStackMode ? (
          <MonitorStackFields stackName={stackName} onStackNameChange={setStackName} rows={stackRows} onRowsChange={setStackRows} fieldErrors={fieldErrors} />
        ) : (
          <>
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <label htmlFor="mon-name" className="block text-sm font-medium">Monitor name</label>
                <input id="mon-name" name="name" type="text" required minLength={2} maxLength={120} autoFocus value={form.name} onChange={(e) => patch({ name: e.target.value })} aria-invalid={fieldErrors.name ? "true" : undefined} className={INPUT_CLS} placeholder="Checkout API" />
                {fieldErrors.name ? <p className="text-xs text-[var(--pg-danger)]">{fieldErrors.name}</p> : null}
              </div>
              <div className="space-y-1.5">
                <label htmlFor="mon-method" className="block text-sm font-medium">HTTP method</label>
                <select id="mon-method" name="httpMethod" value={form.httpMethod} onChange={(e) => patch({ httpMethod: e.target.value as HttpMethod })} className={INPUT_CLS}><option value="GET">GET</option><option value="POST">POST</option></select>
              </div>
            </div>
            <div className="space-y-1.5">
              <label htmlFor="mon-url" className="block text-sm font-medium">Target URL</label>
              <input id="mon-url" name="targetUrl" type="url" required minLength={10} maxLength={2048} autoCorrect="off" autoCapitalize="none" spellCheck={false} value={form.targetUrl} onChange={(e) => patch({ targetUrl: e.target.value })} aria-invalid={fieldErrors.targetUrl ? "true" : undefined} className={`${INPUT_CLS} font-mono`} placeholder="https://api.example.com/health" />
              {fieldErrors.targetUrl ? <p className="text-xs text-[var(--pg-danger)]">{fieldErrors.targetUrl}</p> : null}
            </div>
            {form.httpMethod === "POST" ? (
              <div className="space-y-1.5">
                <label htmlFor="mon-body" className="block text-sm font-medium">Request body (optional JSON)</label>
                <textarea id="mon-body" name="requestBody" rows={2} value={form.requestBody} onChange={(e) => patch({ requestBody: e.target.value })} className="w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] p-2.5 font-mono text-sm" placeholder='{"ping": true}' />
              </div>
            ) : null}
          </>
        )}

        <div className="grid gap-4 sm:grid-cols-3">
          <div className="space-y-1.5"><label htmlFor="mon-interval" className="block text-sm font-medium">Interval (s)</label><input id="mon-interval" type="number" min={30} max={86400} disabled={form.presetMode === "KEEP_ALIVE_10M"} aria-invalid={fieldErrors.intervalSeconds ? "true" : undefined} value={form.presetMode === "KEEP_ALIVE_10M" ? "600" : form.intervalSeconds} onChange={(e) => patch({ intervalSeconds: e.target.value })} className={`tabular-nums ${INPUT_CLS} disabled:opacity-60`} /></div>
          <div className="space-y-1.5"><label htmlFor="mon-degraded" className="block text-sm font-medium">Degraded (ms)</label><input id="mon-degraded" type="number" min={100} max={9500} aria-invalid={fieldErrors.degradedLatencyMs ? "true" : undefined} value={form.degradedLatencyMs} onChange={(e) => patch({ degradedLatencyMs: e.target.value })} className={`tabular-nums ${INPUT_CLS}`} /></div>
          <div className="space-y-1.5"><label htmlFor="mon-timeout" className="block text-sm font-medium">Timeout (ms)</label><input id="mon-timeout" type="number" min={500} max={10000} aria-invalid={fieldErrors.timeoutMs ? "true" : undefined} value={form.timeoutMs} onChange={(e) => patch({ timeoutMs: e.target.value })} className={`tabular-nums ${INPUT_CLS}`} /></div>
        </div>

        {!isStackMode ? (
          <>
            <MonitorHeadersField isEditing={isEditing} previewNames={monitor?.headerNamesPreview ?? []} rotateHeaders={form.rotateHeaders} onStartRotate={() => patch({ rotateHeaders: true })} headers={headers} onChange={setHeaders} />
            <label className="flex items-center gap-2.5 text-sm"><input type="checkbox" checked={form.driftDetectionEnabled} onChange={(e) => patch({ driftDetectionEnabled: e.target.checked })} className="h-4 w-4 rounded" /><span>Enable silent JSON schema drift detection</span></label>
          </>
        ) : null}

        <div className="flex items-center justify-end gap-3 pt-2">
          <button type="button" disabled={busy} onClick={onClose} className="min-h-9 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-4 text-sm font-medium hover:border-[var(--pg-border-strong)]">Cancel</button>
          <button type="submit" disabled={busy} className="min-h-9 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50">{busy ? "Saving..." : isEditing ? "Save changes" : isStackMode ? `Create ${stackRows.length} monitor${stackRows.length === 1 ? "" : "s"}` : "Create monitor"}</button>
        </div>
      </form>
    </dialog>
  );
}
