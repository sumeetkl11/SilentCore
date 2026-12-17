import { Component, Suspense, lazy, useMemo, type ReactNode } from "react";
import { normalizeAnswer } from "./normalizeAnswer";

const LazyAssistantMarkdown = lazy(() => import("./AssistantMarkdown"));

interface FallbackState {
  hasError: boolean;
}

class MarkdownErrorBoundary extends Component<
  { fallback: ReactNode; children: ReactNode },
  FallbackState
> {
  state: FallbackState = { hasError: false };

  static getDerivedStateFromError(): FallbackState {
    return { hasError: true };
  }

  render() {
    return this.state.hasError ? this.props.fallback : this.props.children;
  }
}

function AnswerSkeleton() {
  return (
    <div className="max-w-[72ch] space-y-2 py-1" aria-busy="true" aria-label="Formatting answer">
      <div className="h-3.5 w-3/4 rounded bg-[var(--pg-raised)]" />
      <div className="h-3.5 w-full rounded bg-[var(--pg-raised)]" />
      <div className="h-3.5 w-5/6 rounded bg-[var(--pg-raised)]" />
    </div>
  );
}

export function AssistantAnswerBody({ rawAnswer }: { rawAnswer: string }) {
  const normalized = useMemo(() => normalizeAnswer(rawAnswer), [rawAnswer]);
  const plainFallback = (
    <div className="max-w-[72ch] whitespace-pre-wrap text-sm leading-6 text-[var(--pg-text-secondary)]">
      {normalized}
    </div>
  );

  return (
    <MarkdownErrorBoundary fallback={plainFallback}>
      <Suspense fallback={<AnswerSkeleton />}>
        <LazyAssistantMarkdown content={normalized} />
      </Suspense>
    </MarkdownErrorBoundary>
  );
}
