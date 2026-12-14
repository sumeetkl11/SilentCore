import { GitCommitHorizontal } from "lucide-react";
import { useActiveWorkspace, useWorkspaceActivity } from "./useWorkspaces";

const fmtTime = (iso: string) =>
  new Date(iso).toLocaleString(undefined, { month: "short", day: "numeric", hour: "2-digit", minute: "2-digit" });

export function WorkspaceActivityFeed() {
  const workspace = useActiveWorkspace();
  const activityQuery = useWorkspaceActivity(workspace?.id ?? null);
  const logs = activityQuery.data ?? [];

  if (!workspace) return null;

  return (
    <section className="pg-surface space-y-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      <div className="flex items-center gap-2">
        <GitCommitHorizontal className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
        <h2 className="text-base font-medium text-[var(--pg-text)]">Activity feed</h2>
      </div>

      {activityQuery.isLoading ? (
        <p className="text-sm text-[var(--pg-text-muted)]">Loading activity...</p>
      ) : logs.length === 0 ? (
        <p className="text-sm text-[var(--pg-text-muted)]">No team activity recorded in this workspace yet.</p>
      ) : (
        <ol className="space-y-2 border-l border-[var(--pg-border-strong)] pl-4">
          {logs.map((item) => (
            <li key={item.id} className="relative space-y-0.5 text-sm">
              <span className="absolute -left-[21px] top-1.5 h-2.5 w-2.5 rounded-full border border-[var(--pg-accent)] bg-[var(--pg-bg)]" />
              <p className="text-[var(--pg-text)]">
                <span className="font-medium">{item.actorName}</span> · {item.summary}
              </p>
              <p className="font-mono text-[11px] text-[var(--pg-text-muted)]">
                {item.actionType} · {fmtTime(item.occurredAt)}
              </p>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
