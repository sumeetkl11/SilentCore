import {
  AlertTriangle,
  Check,
  Eye,
  Info,
  OctagonAlert,
  ShieldAlert,
} from "lucide-react";
import type { DriftSeverity, IncidentSeverity } from "../api/types";

export type AnySeverity = DriftSeverity | IncidentSeverity;

interface SeverityMeta {
  label: string;
  toneClass: string;
  Icon: typeof Info;
}

const SEVERITY_MAP: Record<AnySeverity, SeverityMeta> = {
  NONE: {
    label: "None",
    toneClass: "border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-muted)]",
    Icon: Check,
  },
  LEARNING: {
    label: "Learning",
    toneClass: "border-blue-500/30 bg-blue-500/10 text-[var(--pg-info)]",
    Icon: Eye,
  },
  INFO: {
    label: "Info",
    toneClass: "border-blue-500/30 bg-blue-500/10 text-[var(--pg-info)]",
    Icon: Info,
  },
  WARNING: {
    label: "Warning",
    toneClass: "border-amber-500/35 bg-amber-500/12 text-[var(--pg-warn)]",
    Icon: AlertTriangle,
  },
  BREAKING: {
    label: "Breaking",
    toneClass: "border-red-500/40 bg-red-500/14 text-[var(--pg-danger)]",
    Icon: ShieldAlert,
  },
  CRITICAL: {
    label: "Critical",
    toneClass: "border-red-500/45 bg-red-500/18 text-[var(--pg-danger)]",
    Icon: OctagonAlert,
  },
};

export interface SeverityBadgeProps {
  severity: AnySeverity;
  className?: string;
}

export function SeverityBadge({ severity, className = "" }: SeverityBadgeProps) {
  const { label, toneClass, Icon } = SEVERITY_MAP[severity];
  return (
    <span
      className={`pg-badge inline-flex items-center gap-1.5 rounded-md border px-2 py-0.5 text-xs font-medium ${toneClass} ${className}`.trim()}
    >
      <Icon className="h-3.5 w-3.5 shrink-0" strokeWidth={1.75} aria-hidden="true" />
      <span>{label}</span>
    </span>
  );
}
