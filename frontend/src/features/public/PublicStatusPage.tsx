import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Activity, Check, Copy, ShieldAlert, ShieldCheck } from "lucide-react";
import { Link, useParams } from "react-router";
import type { PublicStatusPageDto } from "../../shared/api/waveDTypes";
import { StatusBadge } from "../../shared/ui/StatusBadge";

export function PublicStatusPage() {
  const { slug = "" } = useParams<{ slug: string }>();
  const [copied, setCopied] = useState(false);

  const query = useQuery({
    queryKey: ["public-status", slug],
    enabled: Boolean(slug),
    refetchInterval: 30_000,
    queryFn: async () => {
      const res = await fetch(`/api/v1/public/status/${encodeURIComponent(slug)}`);
      if (!res.ok) throw new Error("Status page not found or unpublished.");
      return (await res.json()) as PublicStatusPageDto;
    },
  });

  if (query.isLoading) {
    return <div className="mx-auto max-w-3xl px-4 py-12 text-sm text-[var(--pg-text-secondary)]">Loading status page...</div>;
  }

  if (query.isError || !query.data) {
    return (
      <main className="mx-auto flex min-h-dvh max-w-xl flex-col items-center justify-center gap-4 px-4 text-center">
        <ShieldAlert className="h-8 w-8 text-[var(--pg-warn)]" strokeWidth={1.5} aria-hidden="true" />
        <h1 className="text-xl font-medium">Status Page Unavailable</h1>
        <p className="text-sm text-[var(--pg-text-secondary)]">
          {query.error instanceof Error ? query.error.message : "Check the status URL and try again."}
        </p>
        <Link to="/" className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-4 py-2 text-sm">
          Back to SilentCore
        </Link>
      </main>
    );
  }

  const page = query.data;
  const badgeUrl = `${window.location.origin}/api/v1/public/status/${page.publicSlug}/badge.svg`;
  const markdownBadge = `[![Uptime](${badgeUrl})](${window.location.href})`;
  const ok = page.overallStatus === "OPERATIONAL";

  return (
    <main className="mx-auto min-h-dvh max-w-3xl space-y-6 px-4 py-10">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <Activity className="h-5 w-5 text-[var(--pg-accent)]" strokeWidth={1.75} aria-hidden="true" />
          <h1 className="text-2xl font-medium tracking-tight">{page.workspaceName} Status</h1>
        </div>
        <div className="flex items-center gap-2">
          <img src={`/api/v1/public/status/${page.publicSlug}/badge.svg`} alt="Uptime badge" className="h-5" />
          <button
            type="button"
            onClick={() => {
              void navigator.clipboard.writeText(markdownBadge);
              setCopied(true);
              setTimeout(() => setCopied(false), 2000);
            }}
            className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-2.5 text-xs text-[var(--pg-text-secondary)] hover:text-[var(--pg-text)]"
          >
            {copied ? <Check className="h-3.5 w-3.5 text-[var(--pg-ok)]" /> : <Copy className="h-3.5 w-3.5" />}
            <span>{copied ? "Copied MD" : "README Badge"}</span>
          </button>
        </div>
      </div>

      <div className={`flex items-center justify-between gap-4 rounded-xl border p-4 ${ok ? "border-emerald-500/35 bg-emerald-500/10" : "border-amber-500/35 bg-amber-500/10"}`}>
        <div className="flex items-center gap-3">
          <ShieldCheck className="h-5 w-5" strokeWidth={1.5} aria-hidden="true" />
          <div>
            <p className="font-medium text-sm">{ok ? "All Systems Operational" : `System Status: ${page.overallStatus}`}</p>
            <p className="text-xs text-[var(--pg-text-secondary)]">Updated {new Date(page.generatedAt).toLocaleString()}</p>
          </div>
        </div>
        <span className="tabular-nums text-lg font-medium">{page.overallUptimePct.toFixed(2)}% (24h)</span>
      </div>

      <div className="divide-y divide-[var(--pg-hairline)] overflow-hidden rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)]">
        {page.monitors.map((m) => (
          <div key={m.id} className="flex flex-wrap items-center justify-between gap-3 px-4 py-3.5">
            <div>
              <p className="text-sm font-medium">{m.name}</p>
              {m.roleLabel ? <p className="text-xs text-[var(--pg-text-muted)]">{m.roleLabel}</p> : null}
            </div>
            <div className="flex items-center gap-3">
              <span className="tabular-nums text-xs text-[var(--pg-text-secondary)]">{m.uptimePct24h.toFixed(2)}% 24h</span>
              <StatusBadge state={m.healthState as never} />
            </div>
          </div>
        ))}
      </div>
    </main>
  );
}
