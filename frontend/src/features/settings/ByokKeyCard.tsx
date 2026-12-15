import { useState, type FormEvent } from "react";
import { AlertCircle, Eye, EyeOff, KeyRound, ShieldCheck, Trash2 } from "lucide-react";
import { ConfirmDialog } from "../../shared/ui/ConfirmDialog";
import { useAiKeyStatus, useDeleteAiKey, useSaveAiKey } from "../ai-usage/useAiUsage";

export function ByokKeyCard() {
  const { data: status, isLoading, isError, error, refetch } = useAiKeyStatus();
  const saveKey = useSaveAiKey();
  const deleteKey = useDeleteAiKey();

  const [apiKey, setApiKey] = useState("");
  const [showInput, setShowInput] = useState(false);
  const [confirmRemove, setConfirmRemove] = useState(false);

  const configured = status?.configured ?? false;

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    const trimmed = apiKey.trim();
    if (trimmed.length < 16) return;
    saveKey.mutate(trimmed, {
      onSuccess: () => {
        setApiKey("");
        setShowInput(false);
      },
    });
  };

  return (
    <section className="pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5 space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
            <KeyRound className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          </div>
          <div>
            <h2 className="text-base font-medium text-[var(--pg-text)]">Own LLM API Key (BYOK)</h2>
            <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
              Provide any LLM API key (OpenAI, Gemini, Anthropic, or compatible providers) for full quota control. Encrypted at rest with AES-256-GCM and never shown in plaintext again.
            </p>
          </div>
        </div>

        <span
          className={`inline-flex items-center gap-1.5 rounded-md border px-2.5 py-1 text-xs font-medium ${
            configured
              ? "border-emerald-500/35 bg-emerald-500/10 text-[var(--pg-ok)]"
              : "border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-secondary)]"
          }`}
        >
          <ShieldCheck className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
          {isLoading ? "Checking..." : configured ? "BYOK active" : "Free server quota (10/day)"}
        </span>
      </div>

      {isError ? (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-red-500/35 bg-red-500/10 px-3.5 py-2.5 text-sm text-[var(--pg-danger)]"
        >
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            <span>{error instanceof Error ? error.message : "Unable to load saved AI API key status."}</span>
          </span>
          <button
            type="button"
            onClick={() => void refetch()}
            className="min-h-8 rounded-md border border-red-500/40 px-2.5 text-xs font-medium"
          >
            Retry
          </button>
        </div>
      ) : null}

      {configured ? (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3.5 py-2.5">
          <div>
            <p className="text-xs text-[var(--pg-text-muted)]">Saved key (write-only)</p>
            <p className="mt-0.5 font-mono text-sm text-[var(--pg-text)]">{status?.maskedKey ?? "••••"}</p>
          </div>
          <button
            type="button"
            onClick={() => setConfirmRemove(true)}
            disabled={deleteKey.isPending}
            className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-red-500/35 bg-red-500/10 px-3 text-xs font-medium text-[var(--pg-danger)] transition-colors hover:bg-red-500/20 disabled:opacity-50"
          >
            <Trash2 className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            <span>Remove key</span>
          </button>
        </div>
      ) : null}

      <form onSubmit={handleSubmit} className="space-y-3">
        <div>
          <label htmlFor="byok-llm-key" className="block text-xs font-medium text-[var(--pg-text-secondary)]">
            {configured ? "Replace saved LLM API key" : "LLM API key (any provider)"}
          </label>
          <div className="mt-1.5 flex flex-col gap-2 sm:flex-row sm:items-center">
            <div className="relative min-w-0 flex-1">
              <input
                id="byok-llm-key"
                type={showInput ? "text" : "password"}
                value={apiKey}
                onChange={(e) => setApiKey(e.target.value)}
                placeholder="sk-... / AIza... / any provider API key"
                autoComplete="off"
                spellCheck={false}
                minLength={16}
                maxLength={256}
                required
                className="min-h-10 w-full rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] pr-10 pl-3 font-mono text-sm text-[var(--pg-text)] placeholder:text-[var(--pg-text-muted)] focus:border-[var(--pg-accent)] focus:outline-none"
              />
              <button
                type="button"
                onClick={() => setShowInput((v) => !v)}
                aria-label={showInput ? "Hide API key" : "Show API key"}
                className="absolute top-1/2 right-2 -translate-y-1/2 rounded p-1.5 text-[var(--pg-text-muted)] hover:text-[var(--pg-text)]"
              >
                {showInput ? <EyeOff className="h-4 w-4" strokeWidth={1.5} /> : <Eye className="h-4 w-4" strokeWidth={1.5} />}
              </button>
            </div>
            <button
              type="submit"
              disabled={saveKey.isPending || apiKey.trim().length < 16}
              className="min-h-10 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] transition-opacity hover:opacity-90 disabled:opacity-50"
            >
              {saveKey.isPending ? "Saving..." : configured ? "Rotate key" : "Save key"}
            </button>
          </div>
          <p className="mt-1.5 text-xs text-[var(--pg-text-muted)]">
            Without a personal key, PulseGuard provides 10 free AI Assistant requests per day using the server key.
          </p>
        </div>
      </form>

      <ConfirmDialog
        open={confirmRemove}
        title="Remove saved AI API key?"
        description="PulseGuard will delete the encrypted key immediately and fall back to the free 10/day server assistant allowance."
        confirmLabel="Remove key"
        destructive
        busy={deleteKey.isPending}
        onCancel={() => setConfirmRemove(false)}
        onConfirm={() => {
          deleteKey.mutate(undefined, { onSuccess: () => setConfirmRemove(false) });
        }}
      />
    </section>
  );
}
