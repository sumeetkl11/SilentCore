import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Copy, ExternalLink, Globe, KeyRound, Trash2 } from "lucide-react";
import { Link } from "react-router";
import { apiRequest } from "../../shared/api/apiClient";
import type { CreatedDeployKeyDto, DeployKeySummaryDto, StatusPageSettingsDto } from "../../shared/api/waveDTypes";
import { useUiStore } from "../../shared/store/uiStore";
import { useWorkspaceStore } from "../../shared/store/workspaceStore";
import { useWorkspacesList } from "./useWorkspaces";

export function WorkspaceDeployAndStatusCard() {
  const qc = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);
  const { data: workspaces = [] } = useWorkspacesList();
  const activeWsId = useWorkspaceStore((s) => s.activeWorkspaceId);
  const activeWs = workspaces.find((w) => w.id === activeWsId) ?? workspaces.find((w) => w.personal);
  const wsMeta = activeWs as (typeof activeWs & { publicSlug?: string | null; statusPageEnabled?: boolean }) | undefined;

  const [slug, setSlug] = useState(wsMeta?.publicSlug ?? "");
  const [enabled, setEnabled] = useState(wsMeta?.statusPageEnabled ?? false);
  const [keyLabel, setKeyLabel] = useState("GitHub Actions Gate");
  const [newToken, setNewToken] = useState<CreatedDeployKeyDto | null>(null);

  const keysQuery = useQuery({
    queryKey: ["deploy-keys", activeWs?.id],
    enabled: Boolean(activeWs && activeWs.role === "OWNER"),
    queryFn: () => apiRequest<DeployKeySummaryDto[]>(`/api/v1/workspaces/${activeWs!.id}/deploy-keys`),
  });

  const saveStatus = useMutation({
    mutationFn: (e: FormEvent) => {
      e.preventDefault();
      return apiRequest<StatusPageSettingsDto>(`/api/v1/workspaces/${activeWs!.id}/status-page`, {
        method: "PUT",
        body: JSON.stringify({ publicSlug: slug, enabled }),
      });
    },
    onSuccess: (res) => {
      setSlug(res.publicSlug ?? "");
      setEnabled(res.enabled);
      void qc.invalidateQueries({ queryKey: ["workspaces"] });
      pushToast("success", "Public status page updated");
    },
    onError: (err) => pushToast("error", err instanceof Error ? err.message : "Failed to save status page"),
  });

  const createKey = useMutation({
    mutationFn: () =>
      apiRequest<CreatedDeployKeyDto>(`/api/v1/workspaces/${activeWs!.id}/deploy-keys`, {
        method: "POST",
        body: JSON.stringify({ label: keyLabel }),
      }),
    onSuccess: (created) => {
      setNewToken(created);
      void qc.invalidateQueries({ queryKey: ["deploy-keys", activeWs?.id] });
      pushToast("success", "Deploy key created (copy it now — shown once)");
    },
    onError: (err) => pushToast("error", err instanceof Error ? err.message : "Failed to create deploy key"),
  });

  const revokeKey = useMutation({
    mutationFn: (keyId: string) =>
      apiRequest<void>(`/api/v1/workspaces/${activeWs!.id}/deploy-keys/${keyId}`, { method: "DELETE" }),
    onSuccess: () => void qc.invalidateQueries({ queryKey: ["deploy-keys", activeWs?.id] }),
  });

  if (!activeWs || activeWs.role !== "OWNER") return null;

  return (
    <div className="grid gap-5 lg:grid-cols-2">
      <form onSubmit={(e) => saveStatus.mutate(e)} className="pg-surface space-y-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
        <div className="flex items-center gap-2">
          <Globe className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} />
          <h3 className="text-sm font-medium">Public Status Page & SVG Badge</h3>
        </div>
        <div className="flex items-center gap-2">
          <input value={slug} onChange={(e) => setSlug(e.target.value)} placeholder="my-app-status" className="w-full rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 py-2 font-mono text-xs" />
          <label className="flex shrink-0 items-center gap-1.5 text-xs">
            <input type="checkbox" checked={enabled} onChange={(e) => setEnabled(e.target.checked)} /> Published
          </label>
        </div>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <button type="submit" disabled={saveStatus.isPending} className="min-h-8 rounded-lg bg-[var(--pg-accent)] px-3 text-xs font-medium text-[var(--pg-accent-ink)]">Save Status Page</button>
          {enabled && slug ? (
            <Link to={`/status/${slug}`} className="inline-flex items-center gap-1 text-xs text-[var(--pg-accent)] hover:underline">
              Open /status/{slug} <ExternalLink className="h-3 w-3" />
            </Link>
          ) : null}
        </div>
      </form>

      <div className="pg-surface space-y-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
        <div className="flex items-center gap-2">
          <KeyRound className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} />
          <h3 className="text-sm font-medium">CI/CD Canary Webhook Keys</h3>
        </div>
        <div className="flex gap-2">
          <input value={keyLabel} onChange={(e) => setKeyLabel(e.target.value)} placeholder="CI pipeline label" className="w-full rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 py-1.5 text-xs" />
          <button type="button" onClick={() => createKey.mutate()} className="shrink-0 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-3 text-xs font-medium">Generate Key</button>
        </div>
        {newToken ? (
          <div className="rounded-lg border border-emerald-500/35 bg-emerald-500/10 p-2.5 text-xs">
            <div className="flex items-center justify-between gap-2">
              <code className="truncate font-mono">{newToken.rawToken}</code>
              <button type="button" onClick={() => void navigator.clipboard.writeText(newToken.rawToken)} aria-label="Copy token"><Copy className="h-3.5 w-3.5" /></button>
            </div>
            <p className="mt-1 text-[11px] text-[var(--pg-text-secondary)]">Use header <code className="font-mono">X-Deploy-Key</code> with <code className="font-mono">POST /api/v1/deploy/canary</code>.</p>
          </div>
        ) : null}
        <ul className="divide-y divide-[var(--pg-hairline)] text-xs">
          {(keysQuery.data ?? []).map((k) => (
            <li key={k.id} className="flex items-center justify-between py-1.5">
              <span>{k.label} <code className="text-[var(--pg-text-muted)]">({k.keyPrefix}...)</code></span>
              <button type="button" onClick={() => revokeKey.mutate(k.id)} aria-label="Revoke key" className="text-[var(--pg-danger)]"><Trash2 className="h-3.5 w-3.5" /></button>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}
