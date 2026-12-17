import { type RefObject } from "react";
import { Check, ChevronRight, Copy } from "lucide-react";
import type { AssistantMode, AssistantResponse } from "../ai-usage/useAiUsage";
import { useUiStore } from "../../shared/store/uiStore";
import { AssistantAnswerBody } from "./AssistantAnswerBody";
import { AssistantErrorBanner, AssistantThinkingPanel } from "./AssistantThinkingSteps";

export interface ChatTurn {
  id: string;
  question: string;
  response: AssistantResponse;
  durationMs: number;
}

interface AssistantAnswerListProps {
  turns: ChatTurn[];
  isPending: boolean;
  pendingQuestion: string;
  mode: AssistantMode;
  isError: boolean;
  error: unknown;
  onRetry?: () => void;
  onAskShorter: (question: string) => void;
  onClear: () => void;
  latestCardRef: RefObject<HTMLElement | null>;
}

function formatDuration(ms: number): string {
  const sec = Math.max(0.1, ms / 1000);
  return `${sec.toFixed(1)} s`;
}

function TurnMetaFooter({
  turn,
  onAskShorter,
  isPending,
}: {
  turn: ChatTurn;
  onAskShorter: (question: string) => void;
  isPending: boolean;
}) {
  const pushToast = useUiStore((s) => s.pushToast);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(turn.response.answer);
      pushToast("success", "Answer copied to clipboard.");
    } catch {
      pushToast("error", "Could not copy answer to clipboard.");
    }
  };

  return (
    <div className="space-y-2.5 border-t border-[var(--pg-hairline)] pt-3">
      {turn.response.truncated ? (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 py-2 text-xs text-[var(--pg-text-secondary)]">
          <span>Answer was cut off at the output limit.</span>
          <button
            type="button"
            disabled={isPending}
            onClick={() => onAskShorter(`${turn.question} (answer briefly in 4-5 bullets)`)}
            className="font-medium text-[var(--pg-text)] underline underline-offset-2 hover:opacity-80 disabled:opacity-50"
          >
            Ask for a shorter version
          </button>
        </div>
      ) : null}

      <div className="flex flex-wrap items-center justify-between gap-3 text-xs text-[var(--pg-text-muted)]">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1 font-mono tabular-nums">
          <span>{turn.response.modelName}</span>
          <span aria-hidden="true">·</span>
          <span>{turn.response.usedByokKey ? "Your key" : "Free tier"}</span>
          <span aria-hidden="true">·</span>
          <span>{formatDuration(turn.durationMs)}</span>
        </div>

        <div className="flex items-center gap-3">
          {turn.response.citations.length > 0 ? (
            <details className="group">
              <summary className="cursor-pointer list-none text-xs text-[var(--pg-text-secondary)] hover:text-[var(--pg-text)]">
                Sources ({turn.response.citations.length})
              </summary>
              <ul className="mt-2 space-y-1 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-2.5 font-mono text-xs text-[var(--pg-text-secondary)]">
                {turn.response.citations.map((cite, idx) => (
                  <li key={`${turn.id}-cite-${idx}`}>{cite}</li>
                ))}
              </ul>
            </details>
          ) : null}

          <CopyAnswerButton onCopy={handleCopy} />
        </div>
      </div>
    </div>
  );
}

function CopyAnswerButton({ onCopy }: { onCopy: () => Promise<void> }) {
  return (
    <button
      type="button"
      onClick={() => void onCopy()}
      className="inline-flex items-center gap-1.5 rounded-md border border-[var(--pg-hairline)] px-2.5 py-1 text-xs font-medium text-[var(--pg-text-secondary)] transition-colors hover:border-[var(--pg-border-strong)] hover:text-[var(--pg-text)]"
    >
      <Copy className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
      <span>Copy</span>
    </button>
  );
}

export function AssistantAnswerList({
  turns,
  isPending,
  pendingQuestion,
  mode,
  isError,
  error,
  onRetry,
  onAskShorter,
  onClear,
  latestCardRef,
}: AssistantAnswerListProps) {
  if (!isPending && !isError && turns.length === 0) return null;

  return (
    <section aria-label="Answers" className="space-y-4">
      {turns.length > 0 ? (
        <div className="flex items-center justify-between text-xs text-[var(--pg-text-muted)]">
          <span className="tabular-nums">
            {turns.length} {turns.length === 1 ? "answer" : "answers"}
          </span>
          <button
            type="button"
            onClick={onClear}
            className="text-xs font-medium text-[var(--pg-text-secondary)] transition-colors hover:text-[var(--pg-text)]"
          >
            Clear
          </button>
        </div>
      ) : null}

      {isPending ? (
        <article className="pg-surface pg-enter space-y-3 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
          <h2 className="text-sm font-medium text-[var(--pg-text)]">{pendingQuestion}</h2>
          <AssistantThinkingPanel mode={mode} />
        </article>
      ) : null}

      {isError ? <AssistantErrorBanner error={error} onRetry={onRetry} /> : null}

      {turns.map((turn, index) =>
        index === 0 ? (
          <article
            key={turn.id}
            ref={latestCardRef}
            className="pg-surface pg-enter space-y-4 rounded-xl border border-[var(--pg-border-strong)] bg-[var(--pg-card)] p-5"
          >
            <div className="flex items-start justify-between gap-3">
              <h2 className="text-sm font-medium text-[var(--pg-text)]">{turn.question}</h2>
              <span className="inline-flex shrink-0 items-center gap-1 text-xs text-[var(--pg-ok)]">
                <Check className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
                <span>Latest</span>
              </span>
            </div>
            <AssistantAnswerBody rawAnswer={turn.response.answer} />
            <TurnMetaFooter turn={turn} onAskShorter={onAskShorter} isPending={isPending} />
          </article>
        ) : (
          <details
            key={turn.id}
            className="group pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)]"
          >
            <summary className="flex cursor-pointer list-none items-center justify-between gap-3 px-5 py-3.5 text-sm">
              <span className="flex min-w-0 items-center gap-2 font-medium text-[var(--pg-text)]">
                <ChevronRight
                  className="h-4 w-4 shrink-0 text-[var(--pg-text-muted)] transition-transform group-open:rotate-90"
                  strokeWidth={1.5}
                  aria-hidden="true"
                />
                <span className="truncate">{turn.question}</span>
              </span>
              <span className="shrink-0 font-mono text-xs tabular-nums text-[var(--pg-text-muted)]">
                {turn.response.modelName} · {formatDuration(turn.durationMs)}
              </span>
            </summary>
            <div className="space-y-4 border-t border-[var(--pg-hairline)] px-5 py-4">
              <AssistantAnswerBody rawAnswer={turn.response.answer} />
              <TurnMetaFooter turn={turn} onAskShorter={onAskShorter} isPending={isPending} />
            </div>
          </details>
        ),
      )}
    </section>
  );
}
