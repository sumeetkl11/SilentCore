export type StatTone = "default" | "ok" | "warn" | "danger";

const TONE_VALUE_CLASS: Record<StatTone, string> = {
  default: "text-[var(--pg-text)]",
  ok: "text-[var(--pg-ok)]",
  warn: "text-[var(--pg-warn)]",
  danger: "text-[var(--pg-danger)]",
};

export interface StatCardProps {
  label: string;
  value: string | number;
  subtext?: string;
  tone?: StatTone;
}

export function StatCard({ label, value, subtext, tone = "default" }: StatCardProps) {
  return (
    <div className="pg-surface flex flex-col justify-between gap-2 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      <span className="text-xs font-normal text-[var(--pg-text-secondary)]">{label}</span>
      <span className={`tabular-nums text-[28px] leading-none font-medium ${TONE_VALUE_CLASS[tone]}`}>
        {value}
      </span>
      {subtext ? (
        <span className="tabular-nums text-xs text-[var(--pg-text-muted)]">{subtext}</span>
      ) : null}
    </div>
  );
}
