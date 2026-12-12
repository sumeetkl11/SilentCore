import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  PauseCircle,
  RotateCw,
  XCircle,
} from "lucide-react";
import type { HealthState } from "../api/types";

interface StatusMeta {
  label: string;
  toneClass: string;
  Icon: typeof CheckCircle2;
}

const STATUS_MAP: Record<HealthState, StatusMeta> = {
  UP: {
    label: "Up",
    toneClass: "border-emerald-500/30 bg-emerald-500/10 text-[var(--pg-ok)]",
    Icon: CheckCircle2,
  },
  DEGRADED: {
    label: "Degraded",
    toneClass: "border-amber-500/30 bg-amber-500/10 text-[var(--pg-warn)]",
    Icon: AlertTriangle,
  },
  CONFIRMED_DOWN: {
    label: "Confirmed down",
    toneClass: "border-red-500/35 bg-red-500/12 text-[var(--pg-danger)]",
    Icon: XCircle,
  },
  RECOVERED: {
    label: "Recovered",
    toneClass: "border-teal-500/30 bg-teal-500/10 text-[var(--pg-accent)]",
    Icon: RotateCw,
  },
  PAUSED: {
    label: "Paused",
    toneClass: "border-[var(--pg-border-strong)] bg-[var(--pg-raised)] text-[var(--pg-text-secondary)]",
    Icon: PauseCircle,
  },
  PENDING: {
    label: "Pending",
    toneClass: "border-blue-500/30 bg-blue-500/10 text-[var(--pg-info)]",
    Icon: Clock,
  },
};

export interface StatusBadgeProps {
  state: HealthState;
  className?: string;
}

export function StatusBadge({ state, className = "" }: StatusBadgeProps) {
  const { label, toneClass, Icon } = STATUS_MAP[state];
  return (
    <span
      className={`pg-badge inline-flex items-center gap-1.5 rounded-md border px-2 py-0.5 text-xs font-medium ${toneClass} ${className}`.trim()}
    >
      <Icon className="h-3.5 w-3.5 shrink-0" strokeWidth={1.75} aria-hidden="true" />
      <span>{label}</span>
    </span>
  );
}
