import { CheckCircle2, AlertTriangle, XCircle } from "lucide-react";

export interface TelemetryPoint {
  label: string;
  latencyMs: number;
  ok: boolean;
}

export interface UptimeBucket {
  label: string;
  uptimePercent: number;
  p95Ms: number;
}

export interface LiveTelemetryChartProps {
  points: TelemetryPoint[];
  uptimeBuckets?: UptimeBucket[];
  p95TargetMs?: number;
  compareBaselineMs?: number;
  subtitle?: string;
}

export function LiveTelemetryChart({
  points,
  uptimeBuckets = [],
  p95TargetMs = 190,
  compareBaselineMs,
  subtitle = "Real-time response latency (ms)",
}: LiveTelemetryChartProps) {
  const safePoints = points.length > 0 ? points : [{ label: "Now", latencyMs: 0, ok: true }];
  const w = 560;
  const h = 164;
  const padL = 38;
  const padR = 14;
  const padT = 16;
  const padB = 26;

  const rawMax = Math.max(200, p95TargetMs + 30, ...safePoints.map((p) => p.latencyMs));
  const maxVal = Math.ceil(rawMax / 50) * 50;
  const plotW = w - padL - padR;
  const plotH = h - padT - padB;

  const coords = safePoints.map((pt, i) => {
    const ratioX = safePoints.length === 1 ? 0.5 : i / (safePoints.length - 1);
    const x = padL + ratioX * plotW;
    const y = padT + (1 - Math.min(maxVal, pt.latencyMs) / maxVal) * plotH;
    return { x, y, pt };
  });

  const firstCoord = coords[0] ?? { x: padL, y: h - padB, pt: safePoints[0]! };
  const lastCoord = coords[coords.length - 1] ?? firstCoord;
  const linePath = coords.map((c, i) => `${i === 0 ? "M" : "L"}${c.x.toFixed(1)},${c.y.toFixed(1)}`).join(" ");
  const areaPath = `${linePath} L${lastCoord.x.toFixed(1)},${h - padB} L${firstCoord.x.toFixed(1)},${h - padB} Z`;
  const p95Y = padT + (1 - Math.min(maxVal, p95TargetMs) / maxVal) * plotH;
  const baseY = compareBaselineMs
    ? padT + (1 - Math.min(maxVal, compareBaselineMs) / maxVal) * plotH
    : null;

  const gridTicks = [Math.round(maxVal * 0.25), Math.round(maxVal * 0.5), Math.round(maxVal * 0.75)];
  const avgLatency = Math.round(safePoints.reduce((acc, p) => acc + p.latencyMs, 0) / safePoints.length);
  const overallUptime =
    uptimeBuckets.length > 0
      ? uptimeBuckets.reduce((acc, b) => acc + b.uptimePercent, 0) / uptimeBuckets.length
      : (safePoints.filter((p) => p.ok).length / safePoints.length) * 100;

  const labelStep = Math.max(1, Math.floor((coords.length - 1) / 4));

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
        <span className="text-[var(--pg-text-secondary)]">{subtitle}</span>
        <div className="flex items-center gap-3 font-mono tabular-nums text-[var(--pg-text-muted)]">
          <span>Avg {avgLatency} ms</span>
          <span>Target &lt; {p95TargetMs} ms</span>
        </div>
      </div>

      <svg
        viewBox={`0 0 ${w} ${h}`}
        className="block h-auto w-full"
        role="img"
        aria-label={`Latency trend chart averaging ${avgLatency} milliseconds with ${overallUptime.toFixed(1)} percent uptime`}
      >
        {gridTicks.map((tick) => {
          const gy = (padT + (1 - tick / maxVal) * plotH).toFixed(1);
          return (
            <g key={tick}>
              <line x1={padL} y1={gy} x2={w - padR} y2={gy} stroke="var(--pg-hairline)" strokeDasharray="3 3" />
              <text x={padL - 6} y={Number(gy) + 4} textAnchor="end" fontSize="11" fill="var(--pg-text-muted)" fontFamily="var(--font-mono)">
                {tick}
              </text>
            </g>
          );
        })}

        {baseY !== null ? (
          <line x1={padL} y1={baseY.toFixed(1)} x2={w - padR} y2={baseY.toFixed(1)} stroke="var(--pg-chart-compare)" strokeWidth="1.25" strokeOpacity="0.65" />
        ) : null}

        <line x1={padL} y1={p95Y.toFixed(1)} x2={w - padR} y2={p95Y.toFixed(1)} stroke="var(--pg-warn)" strokeWidth="1.2" strokeDasharray="5 4" />
        <text x={w - padR} y={p95Y - 4} textAnchor="end" fontSize="11" fill="var(--pg-warn)" fontFamily="var(--font-mono)">
          p95 {p95TargetMs} ms
        </text>

        {coords.length > 1 ? <path d={areaPath} fill="var(--pg-ok)" fillOpacity="0.11" /> : null}
        <path d={linePath} fill="none" stroke="var(--pg-ok)" strokeWidth="2.2" strokeLinejoin="round" strokeLinecap="round" />

        {coords.map((c, idx) =>
          idx === coords.length - 1 || !c.pt.ok ? (
            <circle key={`${c.pt.label}-${idx}`} cx={c.x} cy={c.y} r={c.pt.ok ? 4 : 4.5} fill={c.pt.ok ? "var(--pg-ok)" : "var(--pg-danger)"} />
          ) : null,
        )}

        {coords.map((c, idx) =>
          idx % labelStep === 0 || idx === coords.length - 1 ? (
            <text key={`lbl-${idx}`} x={c.x} y={h - 6} textAnchor="middle" fontSize="11" fill="var(--pg-text-muted)" fontFamily="var(--font-mono)">
              {c.pt.label}
            </text>
          ) : null,
        )}
      </svg>

      <div className="border-t border-[var(--pg-hairline)] pt-3">
        <div className="mb-1.5 flex items-center justify-between gap-2 text-xs">
          <span className="inline-flex items-center gap-1.5 text-[var(--pg-text-secondary)]">
            {overallUptime >= 99 ? (
              <CheckCircle2 className="h-3.5 w-3.5 text-[var(--pg-ok)]" strokeWidth={1.5} aria-hidden="true" />
            ) : overallUptime >= 90 ? (
              <AlertTriangle className="h-3.5 w-3.5 text-[var(--pg-warn)]" strokeWidth={1.5} aria-hidden="true" />
            ) : (
              <XCircle className="h-3.5 w-3.5 text-[var(--pg-danger)]" strokeWidth={1.5} aria-hidden="true" />
            )}
            <span>{uptimeBuckets.length > 0 ? "24-hour uptime heartbeat" : "Recent checks heartbeat"}</span>
          </span>
          <span className="tabular-nums font-mono font-medium text-[var(--pg-ok)]">
            {overallUptime.toFixed(2)}% healthy (latest {lastCoord.pt.latencyMs} ms)
          </span>
        </div>

        <div className="grid grid-cols-24 gap-1" style={{ gridTemplateColumns: `repeat(${Math.max(1, (uptimeBuckets.length > 0 ? uptimeBuckets : safePoints).length)}, minmax(0, 1fr))` }}>
          {(uptimeBuckets.length > 0
            ? uptimeBuckets.map((b, i) => ({ key: `${b.label}-${i}`, ok: b.uptimePercent >= 99, warn: b.uptimePercent >= 90, title: `${b.label}: ${b.uptimePercent.toFixed(1)}% · p95 ${b.p95Ms} ms` }))
            : safePoints.map((p, i) => ({ key: `${p.label}-${i}`, ok: p.ok, warn: false, title: `${p.label}: ${p.latencyMs} ms` }))
          ).map((bar) => (
            <div
              key={bar.key}
              title={bar.title}
              className="h-3.5 rounded-sm transition-opacity hover:opacity-80"
              style={{ backgroundColor: bar.ok ? "var(--pg-ok)" : bar.warn ? "var(--pg-warn)" : "var(--pg-danger)" }}
            />
          ))}
        </div>
      </div>
    </div>
  );
}
