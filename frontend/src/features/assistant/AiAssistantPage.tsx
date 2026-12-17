import { useRef, useState } from "react";
import { BookOpen, MessageSquare, Shield, Wrench } from "lucide-react";
import { Link, useSearchParams } from "react-router";
import { useIncidents } from "../incidents/useIncidents";
import { useAiKeyStatus, useAskAssistant, type AssistantMode } from "../ai-usage/useAiUsage";
import { AssistantAskForm } from "./AssistantAskForm";
import { AssistantAnswerList, type ChatTurn } from "./AssistantAnswerList";

function formatProviderName(raw: string | null | undefined): string {
  if (!raw) return "Custom";
  const upper = raw.toUpperCase();
  if (upper === "OPENAI") return "OpenAI";
  if (upper === "OPENROUTER") return "OpenRouter";
  if (upper === "NVIDIA") return "NVIDIA";
  if (upper === "GROQ") return "Groq";
  if (upper === "ANTHROPIC") return "Anthropic";
  if (upper === "GEMINI") return "Gemini";
  return raw;
}

export function AiAssistantPage() {
  const [searchParams] = useSearchParams();
  const initialIncidentId = searchParams.get("incidentId") ?? "";
  const [mode, setMode] = useState<AssistantMode>(initialIncidentId ? "INCIDENT_QA" : "HELP_GUIDE");
  const [incidentId, setIncidentId] = useState(initialIncidentId);
  const [question, setQuestion] = useState("");
  const [lastSubmitted, setLastSubmitted] = useState("");
  const [turns, setTurns] = useState<ChatTurn[]>([]);
  const latestCardRef = useRef<HTMLElement | null>(null);

  const incidents = useIncidents({}).data ?? [];
  const keyStatus = useAiKeyStatus().data;
  const usingByok = keyStatus?.configured ?? false;
  const askAssistant = useAskAssistant();

  const selectedIncidentId = incidentId || incidents[0]?.id || "";
  const lastRemaining = turns[0]?.response.dailyRemaining ?? null;
  const canSubmit = !askAssistant.isPending && (mode === "HELP_GUIDE" || Boolean(selectedIncidentId));

  const submitQuestion = (text: string) => {
    const trimmed = text.trim();
    if (trimmed.length < 3 || (mode === "INCIDENT_QA" && !selectedIncidentId)) return;
    setLastSubmitted(trimmed);
    const startedAt = performance.now();
    askAssistant.mutate(
      { mode, incidentId: mode === "INCIDENT_QA" ? selectedIncidentId : null, question: trimmed },
      {
        onSuccess: (response) => {
          const durationMs = performance.now() - startedAt;
          const turnId =
            typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
              ? crypto.randomUUID()
              : `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
          setTurns((prev) => [{ id: turnId, question: trimmed, response, durationMs }, ...prev]);
          setQuestion("");
          requestAnimationFrame(() => {
            const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
            latestCardRef.current?.scrollIntoView({
              behavior: reduced ? "auto" : "smooth",
              block: "nearest",
            });
          });
        },
      },
    );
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
            <MessageSquare className="h-5 w-5 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
            <span>AI assistant</span>
          </h1>
          <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
            Diagnose your incidents and get SilentCore setup help in plain language
          </p>
        </div>

        <Link
          to="/settings"
          className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-xs font-medium text-[var(--pg-text)] transition-colors hover:border-[var(--pg-border-strong)]"
        >
          <Shield className="h-3.5 w-3.5 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
          <span>
            {usingByok
              ? `Your key: ${formatProviderName(keyStatus?.provider)}, ${keyStatus?.model ?? "auto"}`
              : lastRemaining !== null
                ? `${lastRemaining} free calls left today`
                : "Free tier: 10/day · Manage key"}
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
          <span>Incident diagnostics</span>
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
          <span>Help guide</span>
        </button>
      </div>

      <AssistantAskForm
        mode={mode}
        incidents={incidents}
        selectedIncidentId={selectedIncidentId}
        onSelectIncident={setIncidentId}
        question={question}
        onQuestionChange={setQuestion}
        onSubmitQuestion={submitQuestion}
        isPending={askAssistant.isPending}
        canSubmit={canSubmit}
      />

      <AssistantAnswerList
        turns={turns}
        isPending={askAssistant.isPending}
        pendingQuestion={lastSubmitted}
        mode={mode}
        isError={askAssistant.isError}
        error={askAssistant.error}
        onRetry={lastSubmitted.length >= 3 ? () => submitQuestion(lastSubmitted) : undefined}
        onAskShorter={submitQuestion}
        onClear={() => setTurns([])}
        latestCardRef={latestCardRef}
      />
    </div>
  );
}
