import type { FormEvent } from "react";
import { Loader2, Send } from "lucide-react";
import type { AssistantMode } from "../ai-usage/useAiUsage";
import type { IncidentSummaryDto } from "../../shared/api/types";

const STARTER_PROMPTS: Record<AssistantMode, readonly string[]> = {
  INCIDENT_QA: [
    "What changed in this incident and what should I check first?",
    "Is this a breaking schema change for downstream clients?",
    "Summarize recent check latency and failure patterns for this monitor",
  ],
  HELP_GUIDE: [
    "How does Keep-Alive 10m prevent Render or Koyeb cold starts?",
    "How does 5-sample schema baseline locking work?",
    "How can I test drift alerts safely with the Chaos Simulator?",
  ],
};

function formatIncidentOption(inc: IncidentSummaryDto): string {
  const sev = inc.severity.charAt(0) + inc.severity.slice(1).toLowerCase();
  const status = inc.status.toLowerCase();
  return `${sev}: ${inc.summary}, ${status}`;
}

interface AssistantAskFormProps {
  mode: AssistantMode;
  incidents: IncidentSummaryDto[];
  selectedIncidentId: string;
  onSelectIncident: (id: string) => void;
  question: string;
  onQuestionChange: (value: string) => void;
  onSubmitQuestion: (text: string) => void;
  isPending: boolean;
  canSubmit: boolean;
}

export function AssistantAskForm({
  mode,
  incidents,
  selectedIncidentId,
  onSelectIncident,
  question,
  onQuestionChange,
  onSubmitQuestion,
  isPending,
  canSubmit,
}: AssistantAskFormProps) {
  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    onSubmitQuestion(question);
  };

  return (
    <div className="pg-surface space-y-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      {mode === "INCIDENT_QA" ? (
        <div>
          <label
            htmlFor="assistant-incident-select"
            className="block text-xs font-medium text-[var(--pg-text-secondary)]"
          >
            Incident
          </label>
          <select
            id="assistant-incident-select"
            value={selectedIncidentId}
            onChange={(e) => onSelectIncident(e.target.value)}
            disabled={incidents.length === 0}
            className="mt-1.5 min-h-10 w-full rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm text-[var(--pg-text)]"
          >
            {incidents.length === 0 ? (
              <option value="">
                No incidents yet — trigger one in Chaos simulator or switch to Help guide
              </option>
            ) : (
              incidents.map((inc) => (
                <option key={inc.id} value={inc.id}>
                  {formatIncidentOption(inc)}
                </option>
              ))
            )}
          </select>
        </div>
      ) : null}

      <div className="flex flex-wrap gap-2">
        {STARTER_PROMPTS[mode].map((prompt) => (
          <button
            key={prompt}
            type="button"
            onClick={() => onSubmitQuestion(prompt)}
            disabled={!canSubmit}
            className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2.5 py-1.5 text-left text-xs text-[var(--pg-text-secondary)] transition-colors hover:border-[var(--pg-border-strong)] hover:text-[var(--pg-text)] disabled:opacity-50"
          >
            {prompt}
          </button>
        ))}
      </div>

      <form onSubmit={handleSubmit} className="space-y-2.5">
        <label htmlFor="assistant-question" className="sr-only">
          Ask SilentCore assistant
        </label>
        <div className="flex flex-col gap-2 sm:flex-row">
          <input
            id="assistant-question"
            type="text"
            value={question}
            onChange={(e) => onQuestionChange(e.target.value)}
            placeholder={
              mode === "INCIDENT_QA"
                ? "Ask about this incident"
                : "Ask about monitors, Keep-Alive 10m, baselines, chaos, or alerts"
            }
            minLength={3}
            maxLength={1000}
            required
            className="min-h-10 min-w-0 flex-1 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm text-[var(--pg-text)] placeholder:text-[var(--pg-text-muted)] focus:border-[var(--pg-accent)] focus:outline-none"
          />
          <button
            type="submit"
            disabled={!canSubmit || question.trim().length < 3}
            className="inline-flex min-h-10 items-center justify-center gap-2 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] transition-opacity hover:opacity-90 disabled:opacity-50"
          >
            {isPending ? (
              <Loader2 className="h-4 w-4 animate-spin" strokeWidth={1.5} aria-hidden="true" />
            ) : (
              <Send className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
            )}
            <span>{isPending ? "Asking" : "Ask"}</span>
          </button>
        </div>
        <p className="text-xs leading-5 text-[var(--pg-text-muted)]">
          Sent: value-free schema diffs, check status and latency, SilentCore docs.
          <br />
          Never sent: raw HTTP bodies, encrypted headers.
        </p>
      </form>
    </div>
  );
}
