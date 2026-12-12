import type { ReactNode } from "react";
import { Activity } from "lucide-react";

export interface EmptyStateProps {
  title: string;
  description: string;
  action?: ReactNode;
}

export function EmptyState({ title, description, action }: EmptyStateProps) {
  return (
    <div className="pg-surface flex flex-col items-start gap-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6">
      <div className="flex h-9 w-9 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-muted)]">
        <Activity className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
      </div>
      <div className="space-y-1">
        <h2 className="text-base font-medium text-[var(--pg-text)]">{title}</h2>
        <p className="max-w-lg text-sm text-[var(--pg-text-secondary)]">{description}</p>
      </div>
      {action ? <div className="pt-1">{action}</div> : null}
    </div>
  );
}
