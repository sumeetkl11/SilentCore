import { useState, type FormEvent } from "react";
import { AlertCircle, BookOpen, Send, Shield, Sparkles, Wrench } from "lucide-react";
import { Link, useSearchParams } from "react-router";
import { ApiError } from "../../shared/api/apiClient";
import { useIncidents } from "../incidents/useIncidents";
import {
  useAiKeyStatus,
  useAskAssistant,
  type AssistantMode,
  type AssistantResponse,
} from "../ai-usage/useAiUsage";

interface ChatTurn {
  id: string;
  question: string;
  response: AssistantResponse;
}

const STARTER_PROMPTS: Record<AssistantMode, readonly string[]> = {
  INCIDENT_QA: [
    "What changed in this incident and what should I check first?",
    "Is this a breaking schema change for downstream clients?",
    "Summarize recent check latency and failure patterns for this monitor.",
  ],
  HELP_GUIDE: [
    "How does Keep-Alive 10m prevent Render or Koyeb cold starts?",
    "How does 5-sample schema baseline locking work?",
    "How can I test drift alerts safely with the Chaos Simulator?",
  ],
};

export function AiAssistantPage() {
  const [searchParams] = useSearchParams();
  const initialIncidentId = searchParams.get("incidentId") ?? "";
  const [mode, setMode] = useState<AssistantMode>(initialIncidentId ? "INCIDENT_QA" : "HELP_GUIDE");
  const [incidentId, setIncidentId] = useState(initialIncidentId);
  const [question, setQuestion] = useState("");
  const [turns, setTurns] = useState<ChatTurn[]>([]);

  const incidents = useIncidents({}).data ?? [];
  const usingByok = useAiKeyStatus().data?.configured ?? false;
  const askAssistant = useAskAssistant();

  const selectedIncidentId = incidentId || incidents[0]?.id || "";
  const lastRemaining = turns[turns.length - 1]?.response.dailyRemaining ?? null;
  const canSubmit = !askAssistant.isPending && (mode === "HELP_GUIDE" || Boolean(selectedIncidentId));
  const isQuotaError = askAssistant.error instanceof ApiError && askAssistant.error.errorCode === "QUOTA_EXCEEDED";

  const submitQuestion = (text: string) => {
    const trimmed = text.trim();
    if (trimmed.length < 3 || (mode === "INCIDENT_QA" && !selectedIncidentId)) return;
    askAssistant.mutate(
      { mode, incidentId: mode === "INCIDENT_QA" ? selectedIncidentId : null, question: trimmed },
      {
        onSuccess: (response) => {
          const turnId =
            typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
              ? crypto.randomUUID()
              : `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
          setTurns((prev) => [...prev, { id: turnId, question: trimmed, response }]);
          setQuestion("");
        },
      },
    );
  };

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    submitQuestion(question);
  };

  const modeBtn = (target: AssistantMode) =>
    `inline-flex min-h-9 items-center gap-2 rounded-lg border px-3.5 text-sm font-medium transition-colors ${
      mode === target
        ? "border-[var(--pg-accent)] bg-[var(--pg-raised)] text-[var(--pg-text)]"
        : "border-[var(--pg-hairline)] text-[var(--pg-text-secondary)] hover:text-[var(--pg-text)]"
    }`;

  return (
    <div className="pg-enter space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="flex items-center gap-2 text-xl font-medium tracking-tight text-[var(--pg-text)]">
            <Sparkles className="h-5 w-5 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
            <span>AI assistant</span>
          </h1>
          <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
            Scoped diagnostics for your own incidents and plain-language SilentCore setup guidance.
          </p>
        </div>

        <Link
          to="/settings"
          className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-xs font-medium text-[var(--pg-text)] hover:border-[var(--pg-border-strong)]"
        >
          <Shield className="h-3.5 w-3.5 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
          <span>
            {usingByok
              ? "BYOK key active"
              : lastRemaining !== null
                ? `${lastRemaining} free calls left today`
                : "Free tier: 10/day · Manage BYOK"}
          </span>
        </Link>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          onClick={() => {
            setMode("INCIDENT_QA");
            askAssistant.reset();
          }}
          className={modeBtn("INCIDENT_QA")}
        >
          <Wrench className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          <span>Incident Diagnostics Q&amp;A</span>
        </button>
        <button
          type="button"
          onClick={() => {
            setMode("HELP_GUIDE");
            askAssistant.reset();
          }}
          className={modeBtn("HELP_GUIDE")}
        >
          <BookOpen className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          <span>SilentCore Help &amp; Guide</span>
        </button>
      </div>

      <div className="pg-surface space-y-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
        {mode === "INCIDENT_QA" ? (
          <div>
            <label htmlFor="assistant-incident-select" className="block text-xs font-medium text-[var(--pg-text-secondary)]">
              Select owned incident
            </label>
            <select
              id="assistant-incident-select"
              value={selectedIncidentId}
              onChange={(e) => setIncidentId(e.target.value)}
              disabled={incidents.length === 0}
              className="mt-1.5 min-h-10 w-full rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm text-[var(--pg-text)]"
            >
              {incidents.length === 0 ? (
                <option value="">No incidents yet — trigger one in Chaos simulator or switch to Help &amp; Guide</option>
              ) : (
                incidents.map((inc) => (
                  <option key={inc.id} value={inc.id}>
                    [{inc.severity}] {inc.summary} ({inc.status})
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
              onClick={() => submitQuestion(prompt)}
              disabled={!canSubmit}
              className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2.5 py-1.5 text-left text-xs text-[var(--pg-text-secondary)] hover:border-[var(--pg-border-strong)] hover:text-[var(--pg-text)] disabled:opacity-50"
            >
              {prompt}
            </button>
          ))}
        </div>

        <form onSubmit={handleSubmit} className="space-y-2.5">
          <label htmlFor="assistant-question" className="sr-only">Ask SilentCore AI Assistant</label>
          <div className="flex flex-col gap-2 sm:flex-row">
            <input
              id="assistant-question"
              type="text"
              value={question}
              onChange={(e) => setQuestion(e.target.value)}
              placeholder={
                mode === "INCIDENT_QA"
                  ? "Ask about this incident's schema diff, status codes, or recommended checks..."
                  : "Ask how to configure monitors, Keep-Alive 10m, baselines, chaos, or alerts..."
              }
              minLength={3}
              maxLength={1000}
              required
              className="min-h-10 min-w-0 flex-1 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm text-[var(--pg-text)] placeholder:text-[var(--pg-text-muted)] focus:border-[var(--pg-accent)] focus:outline-none"
            />
            <button
              type="submit"
              disabled={!canSubmit || question.trim().length < 3}
              className="inline-flex min-h-10 items-center gap-2 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50"
            >
              <Send className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              <span>{askAssistant.isPending ? "Thinking..." : "Ask"}</span>
            </button>
          </div>
          <p className="text-xs text-[var(--pg-text-muted)]">
            Privacy guarantee: only your value-free schema diffs, check status/latency metrics, and SilentCore docs are sent — never raw HTTP bodies or encrypted headers.
          </p>
        </form>

        {askAssistant.isError ? (
          <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-red-500/35 bg-red-500/10 p-3.5 text-sm text-[var(--pg-danger)]">
            <span className="flex items-center gap-2">
              <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
              <span>{askAssistant.error instanceof Error ? askAssistant.error.message : "Unable to get an assistant response."}</span>
            </span>
            {isQuotaError ? (
              <Link to="/settings" className="rounded-md border border-red-500/40 px-2.5 py-1 text-xs font-medium underline">
                Add BYOK key in Settings
              </Link>
            ) : null}
          </div>
        ) : null}
      </div>

      {turns.length > 0 ? (
        <div className="space-y-4">
          {turns.map((turn) => (
            <article key={turn.id} className="pg-surface space-y-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
              <p className="text-sm font-medium text-[var(--pg-text)]">Q: {turn.question}</p>
              <div className="whitespace-pre-wrap text-sm leading-relaxed text-[var(--pg-text-secondary)]">
                {turn.response.answer}
              </div>
              <div className="flex flex-wrap items-center gap-2 pt-1 text-xs text-[var(--pg-text-muted)]">
                <span className="rounded border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5 font-mono">{turn.response.modelName}</span>
                <span className="rounded border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5">
                  {turn.response.usedByokKey ? "BYOK key" : "Server free tier"}
                </span>
                {turn.response.citations.map((cite, idx) => (
                  <span key={`${turn.id}-cite-${idx}`} className="rounded border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5 font-mono">{cite}</span>
                ))}
              </div>
            </article>
          ))}
        </div>
      ) : null}
    </div>
  );
}
