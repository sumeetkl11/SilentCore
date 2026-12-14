import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { Check, Copy, KeyRound, ShieldAlert } from "lucide-react";
import { apiRequest } from "../../shared/api/apiClient";
import { useUiStore } from "../../shared/store/uiStore";

export function RecoveryCodeCard() {
  const pushToast = useUiStore((s) => s.pushToast);
  const [generatedCode, setGeneratedCode] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const generateMutation = useMutation({
    mutationFn: () => apiRequest<{ recoveryCode: string }>("/api/v1/auth/recovery-code", { method: "POST" }),
    onSuccess: (res) => {
      setGeneratedCode(res.recoveryCode);
      setCopied(false);
      pushToast("info", "Recovery code generated — save it securely now");
    },
    onError: (err) => pushToast("error", err instanceof Error ? err.message : "Failed to generate recovery code"),
  });

  const handleCopy = async () => {
    if (!generatedCode) return;
    try {
      await navigator.clipboard.writeText(generatedCode);
      setCopied(true);
    } catch {
      pushToast("error", "Copy failed; please write the code down manually.");
    }
  };

  return (
    <section className="pg-surface space-y-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
            <KeyRound className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          </div>
          <div>
            <h2 className="text-base font-medium text-[var(--pg-text)]">Account recovery code</h2>
            <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
              Single-use SHA-256 backup code to reset your password if email delivery is unavailable. Shown once upon generation.
            </p>
          </div>
        </div>
        <button
          type="button"
          disabled={generateMutation.isPending}
          onClick={() => generateMutation.mutate()}
          className="min-h-9 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-3 text-xs font-medium text-[var(--pg-text)] hover:border-[var(--pg-accent)] disabled:opacity-50"
        >
          {generateMutation.isPending ? "Generating..." : generatedCode ? "Regenerate code" : "Generate recovery code"}
        </button>
      </div>

      {generatedCode ? (
        <div className="space-y-2 rounded-lg border border-amber-500/35 bg-amber-500/10 p-3.5">
          <div className="flex items-center gap-2 text-xs font-medium text-amber-300">
            <ShieldAlert className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            <span>Save this code now — it will never be displayed again.</span>
          </div>
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-[var(--pg-hairline)] bg-[var(--pg-bg)] px-3 py-2">
            <code className="font-mono text-sm text-[var(--pg-text)]">{generatedCode}</code>
            <button type="button" onClick={() => void handleCopy()} className="inline-flex items-center gap-1 text-xs font-medium text-[var(--pg-accent)] hover:underline">
              {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
              <span>{copied ? "Copied" : "Copy"}</span>
            </button>
          </div>
        </div>
      ) : null}
    </section>
  );
}
