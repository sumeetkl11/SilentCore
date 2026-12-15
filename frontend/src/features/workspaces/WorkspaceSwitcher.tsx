import { useState, type FormEvent } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { Building2, Plus } from "lucide-react";
import { queryKeys } from "../../shared/api/queryKeys";
import { useWorkspaceStore } from "../../shared/store/workspaceStore";
import { useUiStore } from "../../shared/store/uiStore";
import { useActiveWorkspace, useCreateWorkspace, useWorkspacesList } from "./useWorkspaces";

export function WorkspaceSwitcher() {
  const qc = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);
  const { data: rawWorkspaces = [] } = useWorkspacesList();
  let seenPersonal = false;
  const workspaces = rawWorkspaces.filter((w, i, arr) => {
    if (w.personal) {
      if (seenPersonal) return false;
      seenPersonal = true;
    }
    return arr.findIndex((x) => x.id === w.id) === i;
  });
  const active = useActiveWorkspace();
  const setActiveWorkspaceId = useWorkspaceStore((s) => s.setActiveWorkspaceId);
  const createWorkspace = useCreateWorkspace();

  const [creating, setCreating] = useState(false);
  const [name, setName] = useState("");

  const switchTo = (nextId: string) => {
    const selected = workspaces.find((w) => w.id === nextId);
    setActiveWorkspaceId(selected?.personal ? null : nextId);
    void qc.invalidateQueries({ queryKey: queryKeys.monitors.all });
    void qc.invalidateQueries({ queryKey: queryKeys.incidents.all });
    void qc.invalidateQueries({ queryKey: queryKeys.alerts.all });
    void qc.invalidateQueries({ queryKey: queryKeys.scheduler.status });
    void qc.invalidateQueries({ queryKey: ["monitor-groups"] });
  };

  const handleCreate = (e: FormEvent) => {
    e.preventDefault();
    const trimmed = name.trim();
    if (trimmed.length < 2) return;
    createWorkspace.mutate(trimmed, {
      onSuccess: (ws) => {
        setName("");
        setCreating(false);
        setActiveWorkspaceId(ws.id);
        void qc.invalidateQueries();
        pushToast("success", `Switched to workspace ${ws.name}`);
      },
      onError: (err) => pushToast("error", err instanceof Error ? err.message : "Failed to create workspace"),
    });
  };

  if (workspaces.length === 0) return null;

  return (
    <div className="space-y-2 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-2.5">
      <div className="flex items-center justify-between gap-2 px-1">
        <span className="inline-flex items-center gap-1.5 text-[11px] font-medium uppercase tracking-wider text-[var(--pg-text-muted)]">
          <Building2 className="h-3 w-3" strokeWidth={1.5} aria-hidden="true" />
          Workspace
        </span>
        <button
          type="button"
          onClick={() => setCreating((v) => !v)}
          aria-label="Create team workspace"
          className="inline-flex items-center gap-0.5 text-[11px] font-medium text-[var(--pg-accent)] hover:underline"
        >
          <Plus className="h-3 w-3" strokeWidth={1.5} aria-hidden="true" />
          Team
        </button>
      </div>

      <select
        aria-label="Active workspace"
        value={active?.id ?? ""}
        onChange={(e) => switchTo(e.target.value)}
        className="min-h-9 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-2.5 text-xs font-medium text-[var(--pg-text)]"
      >
        {workspaces.map((w) => (
          <option key={w.id} value={w.id}>
            {w.name} ({w.role})
          </option>
        ))}
      </select>

      {creating ? (
        <form onSubmit={handleCreate} className="space-y-1.5 pt-1">
          <input
            type="text"
            required
            minLength={2}
            maxLength={80}
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="Team workspace name"
            className="min-h-8 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-2 text-xs text-[var(--pg-text)]"
          />
          <div className="flex gap-1.5">
            <button
              type="submit"
              disabled={createWorkspace.isPending}
              className="min-h-7 flex-1 rounded-md bg-[var(--pg-accent)] px-2 text-xs font-medium text-[var(--pg-accent-ink)] disabled:opacity-50"
            >
              {createWorkspace.isPending ? "Creating..." : "Create"}
            </button>
            <button
              type="button"
              onClick={() => setCreating(false)}
              className="min-h-7 rounded-md border border-[var(--pg-hairline)] px-2 text-xs text-[var(--pg-text-secondary)]"
            >
              Cancel
            </button>
          </div>
        </form>
      ) : null}
    </div>
  );
}
