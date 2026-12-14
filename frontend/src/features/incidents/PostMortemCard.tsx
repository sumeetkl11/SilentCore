import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { Check, Copy, FileText } from "lucide-react";
import { apiRequest } from "../../shared/api/apiClient";
import type { PostMortemDto } from "../../shared/api/waveDTypes";
import { useUiStore } from "../../shared/store/uiStore";

export function PostMortemCard({ incidentId }: { incidentId: string }) {
  const [copied, setCopied] = useState(false);
  const pushToast = useUiStore((s) => s.pushToast);

  const mutation = useMutation({
    mutationFn: () => apiRequest<PostMortemDto>(`/api/v1/incidents/${incidentId}/postmortem`, { method: "POST" }),
    onError: (e) => pushToast("error", e instanceof Error ? e.message : "Failed to generate post-mortem"),
  });

  const data = mutation.data;

  return (
    <section className="pg-surface space-y-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-base font-medium text-[var(--pg-text)]">
            <FileText className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
            <span>Automated Incident Post-Mortem</span>
          </h2>
          <p className="text-xs text-[var(--pg-text-secondary)]">
            Value-free timeline, schema diff summary, and corrective notes in Markdown.
          </p>
        </div>
        <div className="flex items-center gap-2">
          {data ? (
            <button
              type="button"
              onClick={() => {
                void navigator.clipboard.writeText(data.markdown);
                setCopied(true);
                setTimeout(() => setCopied(false), 2000);
              }}
              className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-xs font-medium"
            >
              {copied ? <Check className="h-3.5 w-3.5 text-[var(--pg-ok)]" /> : <Copy className="h-3.5 w-3.5" />}
              <span>{copied ? "Copied" : "Copy Markdown"}</span>
            </button>
          ) : null}
          <button
            type="button"
            disabled={mutation.isPending}
            onClick={() => mutation.mutate()}
            className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-3.5 text-xs font-medium hover:border-[var(--pg-accent)] disabled:opacity-50"
          >
            {mutation.isPending ? "Generating..." : data ? "Regenerate" : "Generate Post-Mortem"}
          </button>
        </div>
      </div>

      {data ? (
        <div className="space-y-2">
          <span className="inline-block rounded border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5 text-[11px] text-[var(--pg-text-muted)]">
            {data.aiGenerated ? "Gemini grounded draft" : "Deterministic SRE draft"} · {new Date(data.generatedAt).toLocaleString()}
          </span>
          <pre className="max-h-80 overflow-auto rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-bg)] p-3 font-mono text-xs whitespace-pre-wrap text-[var(--pg-text-secondary)]">
            {data.markdown}
          </pre>
        </div>
      ) : null}
    </section>
  );
}
