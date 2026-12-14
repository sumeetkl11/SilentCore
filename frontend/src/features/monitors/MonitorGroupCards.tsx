import { useState } from "react";
import { ChevronDown, ChevronRight, Layers } from "lucide-react";
import { Link } from "react-router";
import type { MonitorSummaryDto } from "../../shared/api/types";
import { StatusBadge } from "../../shared/ui/StatusBadge";
import type { MonitorGroupDto } from "../workspaces/useWorkspaces";

export function MonitorGroupCards({
  groups,
  monitors,
}: {
  groups: MonitorGroupDto[];
  monitors: MonitorSummaryDto[];
}) {
  const [collapsed, setCollapsed] = useState<Record<string, boolean>>({});

  if (groups.length === 0) return null;

  return (
    <div className="grid gap-3 md:grid-cols-2">
      {groups.map((g) => {
        const children = monitors.filter((m) => m.groupId === g.id);
        if (children.length === 0) return null;
        const isClosed = Boolean(collapsed[g.id]);
        return (
          <div key={g.id} className="pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-4 space-y-3">
            <button
              type="button"
              onClick={() => setCollapsed((prev) => ({ ...prev, [g.id]: !prev[g.id] }))}
              className="flex w-full items-center justify-between gap-3 text-left"
            >
              <div className="flex items-center gap-2 min-w-0">
                {isClosed ? <ChevronRight className="h-4 w-4 shrink-0" /> : <ChevronDown className="h-4 w-4 shrink-0" />}
                <Layers className="h-4 w-4 shrink-0 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
                <span className="truncate text-sm font-medium text-[var(--pg-text)]">{g.name}</span>
              </div>
              <span className={`shrink-0 rounded-md border px-2 py-0.5 text-xs font-medium ${g.downCount > 0 ? "border-red-500/35 bg-red-500/10 text-[var(--pg-danger)]" : g.degradedCount > 0 ? "border-amber-500/35 bg-amber-500/10 text-[var(--pg-warn)]" : "border-emerald-500/35 bg-emerald-500/10 text-[var(--pg-ok)]"}`}>
                {g.upCount}/{g.totalMonitors} Up
              </span>
            </button>
            {!isClosed ? (
              <ul className="divide-y divide-[var(--pg-hairline)] rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-bg)]">
                {children.map((m) => (
                  <li key={m.id} className="flex items-center justify-between gap-3 px-3 py-2 text-xs">
                    <Link to={`/monitors/${m.id}`} className="truncate font-medium text-[var(--pg-text)] hover:text-[var(--pg-accent)]">
                      {m.roleLabel || m.name}
                    </Link>
                    <StatusBadge state={m.healthState} />
                  </li>
                ))}
              </ul>
            ) : null}
          </div>
        );
      })}
    </div>
  );
}
