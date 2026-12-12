import { useEffect, useId, useRef, useState, type FormEvent } from "react";
import { AlertCircle, Plus, Trash2, X, Zap } from "lucide-react";
import { ApiError } from "../../shared/api/apiClient";
import type { CreateMonitorRequest, HttpMethod, MonitorDetailDto, PresetMode } from "../../shared/api/types";
import { useCreateMonitor, useUpdateMonitor } from "./useMonitors";

interface HeaderPair {
  id: string;
  key: string;
  value: string;
}

export interface MonitorFormModalProps {
  open: boolean;
  monitor?: MonitorDetailDto | null;
  onClose: () => void;
}

const INPUT_CLS =
  "min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)]";

export function MonitorFormModal({ open, monitor, onClose }: MonitorFormModalProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const createMutation = useCreateMonitor();
  const updateMutation = useUpdateMonitor();
  const isEditing = Boolean(monitor);
  const busy = createMutation.isPending || updateMutation.isPending;
  const busyRef = useRef(busy);
  busyRef.current = busy;

  const [name, setName] = useState("");
  const [targetUrl, setTargetUrl] = useState("");
  const [httpMethod, setHttpMethod] = useState<HttpMethod>("GET");
  const [requestBody, setRequestBody] = useState("");
  const [presetMode, setPresetMode] = useState<PresetMode>("STANDARD");
  const [intervalSeconds, setIntervalSeconds] = useState("60");
  const [degradedLatencyMs, setDegradedLatencyMs] = useState("1500");
  const [timeoutMs, setTimeoutMs] = useState("8000");
  const [driftDetectionEnabled, setDriftDetectionEnabled] = useState(true);
  const [rotateHeaders, setRotateHeaders] = useState(false);
  const [headers, setHeaders] = useState<HeaderPair[]>([]);

  useEffect(() => {
    if (!open) return;
    createMutation.reset();
    updateMutation.reset();
    setName(monitor?.name ?? "");
    setTargetUrl(monitor?.targetUrl ?? "");
    setHttpMethod(monitor?.httpMethod ?? "GET");
    setRequestBody(monitor?.requestBody ?? "");
    setPresetMode(monitor?.presetMode ?? "STANDARD");
    setIntervalSeconds(String(monitor?.intervalSeconds ?? 60));
    setDegradedLatencyMs(String(monitor?.degradedLatencyMs ?? 1500));
    setTimeoutMs(String(monitor?.timeoutMs ?? 8000));
    setDriftDetectionEnabled(monitor?.driftDetectionEnabled ?? true);
    setRotateHeaders((monitor?.headerNamesPreview.length ?? 0) === 0);
    setHeaders([]);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, monitor]);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (open && !dialog.open) dialog.showModal();
    else if (!open && dialog.open) dialog.close();
  }, [open]);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog || "closedBy" in HTMLDialogElement.prototype) return;
    const outside = (e: PointerEvent) => {
      const r = dialog.getBoundingClientRect();
      return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
    };
    let down = false;
    const onDown = (e: PointerEvent) => { down = !busyRef.current && outside(e); };
    const onUp = (e: PointerEvent) => { if (!busyRef.current && down && outside(e)) dialog.close(); };
    dialog.addEventListener("pointerdown", onDown);
    dialog.addEventListener("pointerup", onUp);
    return () => {
      dialog.removeEventListener("pointerdown", onDown);
      dialog.removeEventListener("pointerup", onUp);
    };
  }, []);

  const activeError = createMutation.error ?? updateMutation.error;
  const fieldErrors = activeError instanceof ApiError ? (activeError.fieldErrors ?? {}) : {};

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const headerMap: Record<string, string> = {};
    for (const pair of headers) {
      if (pair.key.trim()) headerMap[pair.key.trim()] = pair.value;
    }
    const base: CreateMonitorRequest = {
      name: name.trim(),
      targetUrl: targetUrl.trim(),
      httpMethod,
      requestBody: httpMethod === "POST" && requestBody.trim() ? requestBody : null,
      presetMode,
      intervalSeconds: presetMode === "KEEP_ALIVE_10M" ? 600 : Number(intervalSeconds) || 60,
      degradedLatencyMs: Number(degradedLatencyMs) || 1500,
      timeoutMs: Number(timeoutMs) || 8000,
      driftDetectionEnabled,
    };
    if (isEditing && monitor) {
      await updateMutation.mutateAsync({ id: monitor.id, payload: { ...base, ...(rotateHeaders ? { headers: headerMap } : {}) } });
    } else {
      await createMutation.mutateAsync({ ...base, ...(Object.keys(headerMap).length > 0 ? { headers: headerMap } : {}) });
    }
    onClose();
  };

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      onCancel={(e) => { if (busy) e.preventDefault(); }}
      onClose={() => {
        if (dialogRef.current) dialogRef.current.returnValue = "";
        if (open && !busyRef.current) onClose();
      }}
      {...({ closedby: busy ? "none" : "any" } as Record<string, string>)}
      className="m-auto w-[min(600px,calc(100vw-32px))] rounded-2xl border border-[var(--pg-border-strong)] bg-[var(--pg-card)] p-6 text-[var(--pg-text)] shadow-xl"
    >
      <div className="mb-4 flex items-center justify-between gap-4">
        <h1 id={titleId} className="text-lg font-medium">{isEditing ? "Edit monitor" : "New monitor"}</h1>
        <button type="button" disabled={busy} onClick={onClose} aria-label="Close modal" className="rounded-lg p-1.5 text-[var(--pg-text-muted)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-text)]">
          <X className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
        </button>
      </div>

      {activeError ? (
        <div role="alert" className="mb-4 flex items-start gap-2 rounded-lg border border-red-500/35 bg-red-500/10 px-3 py-2.5 text-sm text-[var(--pg-danger)]">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
          <span>{activeError.message}</span>
        </div>
      ) : null}

      <form onSubmit={handleSubmit} className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-3">
          <div>
            <p className="text-sm font-medium">Schedule preset</p>
            <p className="text-xs text-[var(--pg-text-secondary)]">Keep-Alive pings every 600s to prevent free-tier sleep.</p>
          </div>
          <div className="flex items-center gap-2">
            <button type="button" onClick={() => setPresetMode("STANDARD")} className={`min-h-8 rounded-lg border px-3 text-xs font-medium ${presetMode === "STANDARD" ? "border-[var(--pg-accent)] bg-[var(--pg-card)] text-[var(--pg-accent)]" : "border-[var(--pg-hairline)] text-[var(--pg-text-secondary)]"}`}>
              Standard
            </button>
            <button type="button" onClick={() => { setPresetMode("KEEP_ALIVE_10M"); setIntervalSeconds("600"); }} className={`inline-flex min-h-8 items-center gap-1.5 rounded-lg border px-3 text-xs font-medium ${presetMode === "KEEP_ALIVE_10M" ? "border-[var(--pg-accent)] bg-[var(--pg-accent)] text-[var(--pg-accent-ink)]" : "border-[var(--pg-border-strong)] bg-[var(--pg-card)]"}`}>
              <Zap className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
              <span>10-Minute Keep-Alive</span>
            </button>
          </div>
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <div className="space-y-1.5">
            <label htmlFor="mon-name" className="block text-sm font-medium">Monitor name</label>
            <input id="mon-name" name="name" type="text" required minLength={2} maxLength={120} autoFocus value={name} onChange={(e) => setName(e.target.value)} aria-invalid={fieldErrors.name ? "true" : undefined} className={INPUT_CLS} placeholder="Checkout API" />
            {fieldErrors.name ? <p className="text-xs text-[var(--pg-danger)]">{fieldErrors.name}</p> : null}
          </div>
          <div className="space-y-1.5">
            <label htmlFor="mon-method" className="block text-sm font-medium">HTTP method</label>
            <select id="mon-method" name="httpMethod" value={httpMethod} onChange={(e) => setHttpMethod(e.target.value as HttpMethod)} className={INPUT_CLS}>
              <option value="GET">GET</option>
              <option value="POST">POST</option>
            </select>
          </div>
        </div>

        <div className="space-y-1.5">
          <label htmlFor="mon-url" className="block text-sm font-medium">Target URL</label>
          <input id="mon-url" name="targetUrl" type="url" required minLength={10} maxLength={2048} autoCorrect="off" autoCapitalize="none" spellCheck={false} value={targetUrl} onChange={(e) => setTargetUrl(e.target.value)} aria-invalid={fieldErrors.targetUrl ? "true" : undefined} className={`${INPUT_CLS} font-mono`} placeholder="https://api.example.com/health" />
          {fieldErrors.targetUrl ? <p className="text-xs text-[var(--pg-danger)]">{fieldErrors.targetUrl}</p> : null}
        </div>

        {httpMethod === "POST" ? (
          <div className="space-y-1.5">
            <label htmlFor="mon-body" className="block text-sm font-medium">Request body (optional JSON)</label>
            <textarea id="mon-body" name="requestBody" rows={2} value={requestBody} onChange={(e) => setRequestBody(e.target.value)} className="w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] p-2.5 font-mono text-sm" placeholder='{"ping": true}' />
          </div>
        ) : null}

        <div className="grid gap-4 sm:grid-cols-3">
          <div className="space-y-1.5">
            <label htmlFor="mon-interval" className="block text-sm font-medium">Interval (s)</label>
            <input id="mon-interval" type="number" min={30} max={86400} disabled={presetMode === "KEEP_ALIVE_10M"} value={presetMode === "KEEP_ALIVE_10M" ? "600" : intervalSeconds} onChange={(e) => setIntervalSeconds(e.target.value)} className={`tabular-nums ${INPUT_CLS} disabled:opacity-60`} />
          </div>
          <div className="space-y-1.5">
            <label htmlFor="mon-degraded" className="block text-sm font-medium">Degraded (ms)</label>
            <input id="mon-degraded" type="number" min={100} max={9500} value={degradedLatencyMs} onChange={(e) => setDegradedLatencyMs(e.target.value)} className={`tabular-nums ${INPUT_CLS}`} />
          </div>
          <div className="space-y-1.5">
            <label htmlFor="mon-timeout" className="block text-sm font-medium">Timeout (ms)</label>
            <input id="mon-timeout" type="number" min={500} max={10000} value={timeoutMs} onChange={(e) => setTimeoutMs(e.target.value)} className={`tabular-nums ${INPUT_CLS}`} />
          </div>
        </div>

        <div className="space-y-2 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-bg)] p-3">
          <div className="flex items-center justify-between gap-2">
            <span className="text-sm font-medium">Custom headers (encrypted)</span>
            {isEditing && monitor && monitor.headerNamesPreview.length > 0 && !rotateHeaders ? (
              <button type="button" onClick={() => setRotateHeaders(true)} className="text-xs font-medium text-[var(--pg-accent)] hover:underline">Rotate headers</button>
            ) : (
              <button type="button" onClick={() => setHeaders((prev) => [...prev, { id: crypto.randomUUID(), key: "", value: "" }])} className="inline-flex items-center gap-1 text-xs font-medium text-[var(--pg-accent)] hover:underline">
                <Plus className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
                <span>Add header</span>
              </button>
            )}
          </div>
          {isEditing && monitor && monitor.headerNamesPreview.length > 0 && !rotateHeaders ? (
            <div className="flex flex-wrap gap-1.5">
              {monitor.headerNamesPreview.map((key) => (
                <span key={key} className="rounded-md border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5 font-mono text-xs text-[var(--pg-text-secondary)]">
                  {key}: ••••••
                </span>
              ))}
            </div>
          ) : (
            <div className="space-y-2">
              {headers.map((pair) => (
                <div key={pair.id} className="flex items-center gap-2">
                  <input type="text" placeholder="Header name" aria-label="Header name" value={pair.key} onChange={(e) => setHeaders((prev) => prev.map((h) => (h.id === pair.id ? { ...h, key: e.target.value } : h)))} className="min-h-9 flex-1 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-2.5 font-mono text-xs" />
                  <input type="password" placeholder="Secret value" aria-label="Header value" value={pair.value} onChange={(e) => setHeaders((prev) => prev.map((h) => (h.id === pair.id ? { ...h, value: e.target.value } : h)))} className="min-h-9 flex-1 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-2.5 font-mono text-xs" />
                  <button type="button" aria-label="Remove header" onClick={() => setHeaders((prev) => prev.filter((h) => h.id !== pair.id))} className="rounded-lg p-2 text-[var(--pg-text-muted)] hover:text-[var(--pg-danger)]">
                    <Trash2 className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>

        <label className="flex items-center gap-2.5 text-sm">
          <input type="checkbox" checked={driftDetectionEnabled} onChange={(e) => setDriftDetectionEnabled(e.target.checked)} className="h-4 w-4 rounded" />
          <span>Enable silent JSON schema drift detection</span>
        </label>

        <div className="flex items-center justify-end gap-3 pt-2">
          <button type="button" disabled={busy} onClick={onClose} className="min-h-9 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-4 text-sm font-medium hover:border-[var(--pg-border-strong)]">Cancel</button>
          <button type="submit" disabled={busy} className="min-h-9 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50">
            {busy ? "Saving..." : isEditing ? "Save changes" : "Create monitor"}
          </button>
        </div>
      </form>
    </dialog>
  );
}
