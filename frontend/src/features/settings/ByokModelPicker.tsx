import { AlertCircle, Loader2, RefreshCw } from "lucide-react";
import type { DiscoveredModelDto } from "../ai-usage/useAiUsage";

export const BYOK_PROVIDERS = [
  { id: "AUTO", label: "Auto-detect from key prefix" },
  { id: "GROQ", label: "Groq (gsk_...)" },
  { id: "NVIDIA", label: "NVIDIA NIM (nvapi-...)" },
  { id: "GEMINI", label: "Google Gemini (AIza...)" },
  { id: "ANTHROPIC", label: "Anthropic Claude (sk-ant-...)" },
  { id: "OPENAI", label: "OpenAI (sk-...)" },
  { id: "OPENROUTER", label: "OpenRouter (sk-or-...)" },
] as const;

interface ByokModelPickerProps {
  canDiscover: boolean;
  isDiscovering: boolean;
  discoverError: unknown;
  models: DiscoveredModelDto[];
  discoveredProvider: string | null;
  selectedModel: string;
  onModelChange: (model: string) => void;
  onLoadModels: () => void;
  canSave: boolean;
  isSaving: boolean;
  configured: boolean;
}

export function ByokModelPicker({
  canDiscover,
  isDiscovering,
  discoverError,
  models,
  discoveredProvider,
  selectedModel,
  onModelChange,
  onLoadModels,
  canSave,
  isSaving,
  configured,
}: ByokModelPickerProps) {
  return (
    <>
      <div className="flex flex-wrap items-end gap-2">
        <button
          type="button"
          disabled={!canDiscover || isDiscovering}
          onClick={onLoadModels}
          className="inline-flex min-h-10 items-center gap-2 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-3.5 text-sm font-medium text-[var(--pg-text)] hover:border-[var(--pg-accent)] disabled:opacity-50"
        >
          {isDiscovering ? <Loader2 className="h-4 w-4 animate-spin" /> : <RefreshCw className="h-4 w-4" strokeWidth={1.5} />}
          <span>{isDiscovering ? "Loading models..." : "Load available models"}</span>
        </button>

        {models.length > 0 ? (
          <div className="min-w-[220px] flex-1">
            <label htmlFor="byok-model-select" className="block text-xs font-medium text-[var(--pg-text-secondary)]">
              Valid models for {discoveredProvider} ({models.length} found — lightweight ranked first)
            </label>
            <select
              id="byok-model-select"
              value={selectedModel}
              onChange={(e) => onModelChange(e.target.value)}
              className="mt-1 min-h-10 w-full rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 font-mono text-xs text-[var(--pg-text)]"
            >
              {models.map((m) => (
                <option key={m.id} value={m.id}>
                  {m.id}{m.lightweight ? " (Fast / Low-token)" : ""}
                </option>
              ))}
            </select>
          </div>
        ) : (
          <div className="min-w-[200px] flex-1">
            <label htmlFor="byok-model-manual" className="block text-xs font-medium text-[var(--pg-text-secondary)]">
              Model ID (optional — auto-selects fast low-token model)
            </label>
            <input
              id="byok-model-manual"
              type="text"
              value={selectedModel}
              onChange={(e) => onModelChange(e.target.value)}
              placeholder="Leave blank for fast default or click Load models"
              maxLength={120}
              className="mt-1 min-h-10 w-full rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 font-mono text-xs text-[var(--pg-text)] placeholder:text-[var(--pg-text-muted)]"
            />
          </div>
        )}

        <button
          type="submit"
          disabled={!canSave}
          className="min-h-10 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] transition-opacity hover:opacity-90 disabled:opacity-50"
        >
          {isSaving ? "Saving..." : configured ? "Save / Rotate" : "Save key & model"}
        </button>
      </div>

      {discoverError ? (
        <div role="alert" className="flex items-start gap-2 rounded-lg border border-red-500/35 bg-red-500/10 px-3 py-2 text-xs text-[var(--pg-danger)]">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.5} />
          <span>{discoverError instanceof Error ? discoverError.message : "Could not fetch models from provider."}</span>
        </div>
      ) : null}
    </>
  );
}
