import { useEffect, useState, type FormEvent } from "react";
import { AlertCircle, Eye, EyeOff, KeyRound, ShieldCheck, Trash2 } from "lucide-react";
import { ConfirmDialog } from "../../shared/ui/ConfirmDialog";
import {
  useAiKeyStatus,
  useDeleteAiKey,
  useDiscoverAiModels,
  useSaveAiKey,
  type DiscoveredModelDto,
} from "../ai-usage/useAiUsage";
import { BYOK_PROVIDERS, ByokModelPicker } from "./ByokModelPicker";

export function ByokKeyCard() {
  const { data: status, isLoading, isError, error, refetch } = useAiKeyStatus();
  const saveKey = useSaveAiKey();
  const deleteKey = useDeleteAiKey();
  const discoverModels = useDiscoverAiModels();

  const [apiKey, setApiKey] = useState("");
  const [provider, setProvider] = useState("AUTO");
  const [selectedModel, setSelectedModel] = useState("");
  const [models, setModels] = useState<DiscoveredModelDto[]>([]);
  const [discoveredProvider, setDiscoveredProvider] = useState<string | null>(null);
  const [showInput, setShowInput] = useState(false);
  const [confirmRemove, setConfirmRemove] = useState(false);

  const configured = status?.configured ?? false;

  useEffect(() => {
    if (status?.model && !selectedModel) setSelectedModel(status.model);
  }, [status?.model, selectedModel]);

  const handleLoadModels = () => {
    const trimmed = apiKey.trim();
    if (!trimmed && !configured) return;
    discoverModels.mutate(
      {
        apiKey: trimmed || undefined,
        provider: provider === "AUTO" ? (trimmed ? undefined : status?.provider ?? undefined) : provider,
      },
      {
        onSuccess: (res) => {
          setModels(res.models);
          setDiscoveredProvider(res.provider);
          setSelectedModel((prev) =>
            res.models.some((m) => m.id === prev) ? prev : res.recommendedModel,
          );
        },
      },
    );
  };

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    const trimmed = apiKey.trim();
    if (!trimmed && !configured) return;
    saveKey.mutate(
      {
        apiKey: trimmed || undefined,
        provider: provider === "AUTO" ? (trimmed ? undefined : status?.provider ?? undefined) : provider,
        model: selectedModel.trim() || undefined,
      },
      {
        onSuccess: (saved) => {
          setApiKey("");
          setShowInput(false);
          if (saved.model) setSelectedModel(saved.model);
        },
      },
    );
  };

  const canDiscover = apiKey.trim().length >= 16 || configured;
  const canSave = (apiKey.trim().length >= 16 || (configured && selectedModel.trim().length > 0)) && !saveKey.isPending;

  return (
    <section className="pg-surface space-y-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
            <KeyRound className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          </div>
          <div>
            <h2 className="text-base font-medium text-[var(--pg-text)]">Own LLM API Key (BYOK)</h2>
            <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
              Connect Groq, NVIDIA NIM, Google Gemini, Anthropic Claude, OpenAI, or OpenRouter. Fetch valid models directly from your key and pick lightweight options for lower token usage.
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
          {isLoading ? "Checking..." : configured ? `${status?.provider ?? "BYOK"} · ${status?.model ?? "default"}` : "Free server tier (10/day)"}
        </span>
      </div>

      {isError ? (
        <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-red-500/35 bg-red-500/10 px-3.5 py-2.5 text-sm text-[var(--pg-danger)]">
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            <span>{error instanceof Error ? error.message : "Unable to load saved AI API key status."}</span>
          </span>
          <button type="button" onClick={() => void refetch()} className="min-h-8 rounded-md border border-red-500/40 px-2.5 text-xs font-medium">
            Retry
          </button>
        </div>
      ) : null}

      {configured ? (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3.5 py-2.5">
          <div>
            <p className="text-xs text-[var(--pg-text-muted)]">Saved key ({status?.provider ?? "AUTO"}) · Model: <span className="font-mono text-[var(--pg-text)]">{status?.model ?? "default"}</span></p>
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
        <div className="grid gap-3 sm:grid-cols-3">
          <div>
            <label htmlFor="byok-provider" className="block text-xs font-medium text-[var(--pg-text-secondary)]">Provider</label>
            <select
              id="byok-provider"
              value={provider}
              onChange={(e) => setProvider(e.target.value)}
              className="mt-1.5 min-h-10 w-full rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm text-[var(--pg-text)] focus:border-[var(--pg-accent)] focus:outline-none"
            >
              {BYOK_PROVIDERS.map((p) => (
                <option key={p.id} value={p.id}>{p.label}</option>
              ))}
            </select>
          </div>
          <div className="sm:col-span-2">
            <label htmlFor="byok-llm-key" className="block text-xs font-medium text-[var(--pg-text-secondary)]">
              {configured ? "New API key (optional when changing model)" : "LLM API key"}
            </label>
            <div className="relative mt-1.5">
              <input
                id="byok-llm-key"
                type={showInput ? "text" : "password"}
                value={apiKey}
                onChange={(e) => setApiKey(e.target.value)}
                placeholder="gsk_... / nvapi-... / AIza... / sk-ant-... / sk-..."
                autoComplete="off"
                spellCheck={false}
                maxLength={256}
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
          </div>
        </div>

        <ByokModelPicker
          canDiscover={canDiscover}
          isDiscovering={discoverModels.isPending}
          discoverError={discoverModels.isError ? discoverModels.error : null}
          models={models}
          discoveredProvider={discoveredProvider}
          selectedModel={selectedModel}
          onModelChange={setSelectedModel}
          onLoadModels={handleLoadModels}
          canSave={canSave}
          isSaving={saveKey.isPending}
          configured={configured}
        />

        <p className="text-xs text-[var(--pg-text-muted)]">
          Without a personal key, SilentCore provides 10 free AI Assistant requests per day using the server key.
        </p>
      </form>

      <ConfirmDialog
        open={confirmRemove}
        title="Remove saved AI API key?"
        description="SilentCore will delete the encrypted key immediately and fall back to the free 10/day server assistant allowance."
        confirmLabel="Remove key"
        destructive
        busy={deleteKey.isPending}
        onCancel={() => setConfirmRemove(false)}
        onConfirm={() => {
          deleteKey.mutate(undefined, { onSuccess: () => { setConfirmRemove(false); setModels([]); setSelectedModel(""); } });
        }}
      />
    </section>
  );
}
