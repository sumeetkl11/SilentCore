import { Plus, Trash2 } from "lucide-react";
import type { BatchCreateMonitorsRequest, HttpMethod, PresetMode } from "../../shared/api/types";

export type FormMode = "single" | "stack";
export type PlatformTag = "Vercel" | "Render" | "Railway" | "Custom";
export type HeaderPair = { id: string; key: string; value: string };
export type StackEndpointDraft = {
  id: string; label: string; platform: PlatformTag;
  targetUrl: string; httpMethod: HttpMethod; driftDetectionEnabled: boolean;
};

export const INPUT_CLS =
  "min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)]";
const PLATFORMS: PlatformTag[] = ["Vercel", "Render", "Railway", "Custom"];
const MAX_ENDPOINTS = 5;

export const createDefaultStackRows = (): StackEndpointDraft[] => [
  { id: crypto.randomUUID(), label: "Frontend", platform: "Vercel", targetUrl: "", httpMethod: "GET", driftDetectionEnabled: false },
  { id: crypto.randomUUID(), label: "Backend", platform: "Render", targetUrl: "", httpMethod: "GET", driftDetectionEnabled: true },
];

export function buildBatchPayload(
  stackName: string,
  rows: StackEndpointDraft[],
  shared: { presetMode: PresetMode; intervalSeconds: number; degradedLatencyMs: number; timeoutMs: number },
): BatchCreateMonitorsRequest {
  const prefix = stackName.trim().slice(0, 80);
  return {
    ...(prefix ? { stackName: prefix } : {}),
    endpoints: rows.map((row, idx) => {
      const role = row.label.trim() || `Endpoint ${idx + 1}`;
      const tagged = row.platform === "Custom" ? role : `${role} (${row.platform})`;
      const full = (prefix ? `${prefix} — ${tagged}` : tagged).slice(0, 120).trim();
      return {
        ...shared,
        name: full.length >= 2 ? full : `Endpoint ${idx + 1}`,
        targetUrl: row.targetUrl.trim(),
        httpMethod: row.httpMethod,
        requestBody: null,
        driftDetectionEnabled: row.driftDetectionEnabled,
      };
    }),
  };
}

export function MonitorModeSwitcher({ mode, onChange, disabled = false }: { mode: FormMode; onChange: (m: FormMode) => void; disabled?: boolean }) {
  const btn = (active: boolean) =>
    `min-h-9 flex-1 rounded-lg border px-3 text-xs font-medium disabled:opacity-50 ${active ? "border-[var(--pg-accent)] bg-[var(--pg-accent)] text-[var(--pg-accent-ink)]" : "border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-secondary)] hover:border-[var(--pg-border-strong)]"}`;
  return (
    <div className="flex gap-2" role="group" aria-label="Monitor creation mode">
      <button type="button" disabled={disabled} aria-pressed={mode === "single"} onClick={() => onChange("single")} className={btn(mode === "single")}>Single Endpoint</button>
      <button type="button" disabled={disabled} aria-pressed={mode === "stack"} onClick={() => onChange("stack")} className={btn(mode === "stack")}>Full-Stack Pair (Frontend + Backend)</button>
    </div>
  );
}

export function MonitorHeadersField({
  isEditing, previewNames, rotateHeaders, onStartRotate, headers, onChange,
}: {
  isEditing: boolean; previewNames: string[]; rotateHeaders: boolean;
  onStartRotate: () => void; headers: HeaderPair[]; onChange: (next: HeaderPair[]) => void;
}) {
  const masked = isEditing && previewNames.length > 0 && !rotateHeaders;
  return (
    <div className="space-y-2 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-bg)] p-3">
      <div className="flex items-center justify-between gap-2">
        <span className="text-sm font-medium">Custom headers (encrypted)</span>
        {masked ? (
          <button type="button" onClick={onStartRotate} className="text-xs font-medium text-[var(--pg-accent)] hover:underline">Rotate headers</button>
        ) : (
          <button type="button" onClick={() => onChange([...headers, { id: crypto.randomUUID(), key: "", value: "" }])} className="inline-flex items-center gap-1 text-xs font-medium text-[var(--pg-accent)] hover:underline">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" /><span>Add header</span>
          </button>
        )}
      </div>
      {masked ? (
        <div className="flex flex-wrap gap-1.5">
          {previewNames.map((k) => <span key={k} className="rounded-md border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5 font-mono text-xs text-[var(--pg-text-secondary)]">{k}: ••••••</span>)}
        </div>
      ) : (
        <div className="space-y-2">
          {headers.map((pair) => (
            <div key={pair.id} className="flex items-center gap-2">
              <input type="text" placeholder="Header name" aria-label="Header name" value={pair.key} onChange={(e) => onChange(headers.map((h) => (h.id === pair.id ? { ...h, key: e.target.value } : h)))} className="min-h-9 flex-1 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-2.5 font-mono text-xs" />
              <input type="password" placeholder="Secret value" aria-label="Header value" value={pair.value} onChange={(e) => onChange(headers.map((h) => (h.id === pair.id ? { ...h, value: e.target.value } : h)))} className="min-h-9 flex-1 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-2.5 font-mono text-xs" />
              <button type="button" aria-label="Remove header" onClick={() => onChange(headers.filter((h) => h.id !== pair.id))} className="rounded-lg p-2 text-[var(--pg-text-muted)] hover:text-[var(--pg-danger)]"><Trash2 className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" /></button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

export function MonitorStackFields({
  stackName, onStackNameChange, rows, onRowsChange, fieldErrors = {},
}: {
  stackName: string; onStackNameChange: (val: string) => void;
  rows: StackEndpointDraft[]; onRowsChange: (next: StackEndpointDraft[]) => void;
  fieldErrors?: Record<string, string>;
}) {
  const updateRow = (id: string, patch: Partial<StackEndpointDraft>) =>
    onRowsChange(rows.map((r) => (r.id === id ? { ...r, ...patch } : r)));

  return (
    <div className="space-y-3">
      <div className="space-y-1">
        <label htmlFor="mon-stack-name" className="block text-sm font-medium">Project / Stack name prefix</label>
        <input id="mon-stack-name" type="text" maxLength={80} value={stackName} onChange={(e) => onStackNameChange(e.target.value)} aria-invalid={fieldErrors.stackName ? "true" : undefined} className={INPUT_CLS} placeholder="Chef Craft" />
        <p className="text-xs text-[var(--pg-text-secondary)]">Prefixes each endpoint, e.g. "{stackName.trim() || "Chef Craft"} — Frontend (Vercel)".</p>
        {fieldErrors.stackName ? <p className="text-xs text-[var(--pg-danger)]">{fieldErrors.stackName}</p> : null}
        {fieldErrors.endpoints ? <p className="text-xs text-[var(--pg-danger)]">{fieldErrors.endpoints}</p> : null}
      </div>

      <div className="space-y-2.5">
        {rows.map((row, idx) => {
          const nameErr = fieldErrors[`endpoints[${idx}].name`];
          const urlErr = fieldErrors[`endpoints[${idx}].targetUrl`];
          return (
            <div key={row.id} className="space-y-2 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-bg)] p-3">
              <div className="flex items-center justify-between gap-2">
                <span className="text-xs font-medium text-[var(--pg-text-secondary)]">Endpoint {idx + 1}</span>
                {rows.length > 1 ? (
                  <button type="button" aria-label={`Remove endpoint ${idx + 1}`} onClick={() => onRowsChange(rows.filter((r) => r.id !== row.id))} className="rounded p-1 text-[var(--pg-text-muted)] hover:text-[var(--pg-danger)]"><Trash2 className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" /></button>
                ) : null}
              </div>
              <div className="grid gap-2 sm:grid-cols-3">
                <input type="text" aria-label={`Endpoint ${idx + 1} label`} aria-invalid={nameErr ? "true" : undefined} maxLength={40} value={row.label} onChange={(e) => updateRow(row.id, { label: e.target.value })} className={INPUT_CLS} placeholder={idx === 0 ? "Frontend" : "Backend"} />
                <select aria-label={`Endpoint ${idx + 1} platform`} value={row.platform} onChange={(e) => updateRow(row.id, { platform: e.target.value as PlatformTag })} className={INPUT_CLS}>
                  {PLATFORMS.map((p) => <option key={p} value={p}>{p}</option>)}
                </select>
                <select aria-label={`Endpoint ${idx + 1} HTTP method`} value={row.httpMethod} onChange={(e) => updateRow(row.id, { httpMethod: e.target.value as HttpMethod })} className={INPUT_CLS}>
                  <option value="GET">GET</option><option value="POST">POST</option>
                </select>
              </div>
              {nameErr ? <p className="text-xs text-[var(--pg-danger)]">{nameErr}</p> : null}
              <input type="url" required minLength={10} maxLength={2048} autoCorrect="off" autoCapitalize="none" spellCheck={false} aria-label={`Endpoint ${idx + 1} URL`} aria-invalid={urlErr ? "true" : undefined} value={row.targetUrl} onChange={(e) => updateRow(row.id, { targetUrl: e.target.value })} className={`${INPUT_CLS} font-mono`} placeholder={row.driftDetectionEnabled ? "https://chefcraft-app.onrender.com/health" : "https://chef-craft.vercel.app/"} />
              {urlErr ? <p className="text-xs text-[var(--pg-danger)]">{urlErr}</p> : null}
              <label className="flex items-start gap-2 text-xs">
                <input type="checkbox" checked={row.driftDetectionEnabled} onChange={(e) => updateRow(row.id, { driftDetectionEnabled: e.target.checked })} className="mt-0.5 h-3.5 w-3.5 rounded" />
                <span><span className="font-medium text-[var(--pg-text)]">JSON schema drift detection</span>{" "}<span className="text-[var(--pg-text-secondary)]">{row.driftDetectionEnabled ? "(Recommended for JSON /health APIs.)" : "(Off by default for HTML frontends — HTML pages have no JSON schema.)"}</span></span>
              </label>
            </div>
          );
        })}
      </div>

      {rows.length < MAX_ENDPOINTS ? (
        <button type="button" onClick={() => onRowsChange([...rows, { id: crypto.randomUUID(), label: `Service ${rows.length + 1}`, platform: "Railway", targetUrl: "", httpMethod: "GET", driftDetectionEnabled: true }])} className="inline-flex items-center gap-1.5 text-xs font-medium text-[var(--pg-accent)] hover:underline">
          <Plus className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" /><span>Add endpoint ({rows.length}/{MAX_ENDPOINTS})</span>
        </button>
      ) : null}
    </div>
  );
}
