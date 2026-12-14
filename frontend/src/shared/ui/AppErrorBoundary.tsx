import { Component, type ErrorInfo, type ReactNode } from "react";
import { AlertTriangle, RotateCcw } from "lucide-react";
import { isRouteErrorResponse, Link, useRouteError } from "react-router";
import { reportClientError } from "../analytics/errorReporting";

interface FallbackProps {
  title: string;
  message: string;
  onRetry?: () => void;
  onNavigateHome?: () => void;
}

function ErrorFallbackCard({ title, message, onRetry, onNavigateHome }: FallbackProps) {
  return (
    <main className="flex min-h-dvh items-center justify-center bg-[var(--pg-bg)] px-4 py-12 text-[var(--pg-text)]">
      <div className="pg-surface w-full max-w-md space-y-4 rounded-2xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6">
        <div className="flex h-10 w-10 items-center justify-center rounded-xl border border-red-500/35 bg-red-500/10 text-[var(--pg-danger)]">
          <AlertTriangle className="h-5 w-5" strokeWidth={1.5} aria-hidden="true" />
        </div>
        <div className="space-y-1.5">
          <h1 className="text-lg font-medium tracking-tight">{title}</h1>
          <p className="text-sm text-[var(--pg-text-secondary)]">{message}</p>
        </div>
        <div className="flex flex-wrap items-center gap-3 pt-1">
          <button
            type="button"
            onClick={onRetry ?? (() => window.location.reload())}
            className="inline-flex min-h-9 items-center gap-2 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90"
          >
            <RotateCcw className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
            <span>Reload page</span>
          </button>
          <Link
            to="/"
            onClick={onNavigateHome}
            className="inline-flex min-h-9 items-center rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-4 text-sm font-medium hover:opacity-90"
          >
            Go home
          </Link>
        </div>
      </div>
    </main>
  );
}

export function AppErrorBoundary() {
  const err = useRouteError();
  let title = "Something went wrong";
  let message = "An unexpected interface error occurred. Please reload or return home.";

  if (isRouteErrorResponse(err)) {
    title = `Error ${err.status}`;
    message = err.statusText || message;
  } else if (err instanceof Error && err.message) {
    message = err.message;
  }

  return <ErrorFallbackCard title={title} message={message} />;
}

interface CrashBoundaryProps {
  children: ReactNode;
  resetKey?: string;
}

interface CrashBoundaryState {
  hasError: boolean;
}

export class CrashBoundary extends Component<CrashBoundaryProps, CrashBoundaryState> {
  state: CrashBoundaryState = { hasError: false };

  static getDerivedStateFromError(): CrashBoundaryState {
    return { hasError: true };
  }

  componentDidUpdate(prevProps: CrashBoundaryProps): void {
    if (this.state.hasError && prevProps.resetKey !== this.props.resetKey) {
      this.setState({ hasError: false });
    }
  }

  componentDidCatch(error: Error, _info: ErrorInfo): void {
    reportClientError(error, "crash-boundary");
  }

  render(): ReactNode {
    if (this.state.hasError) {
      return (
        <ErrorFallbackCard
          title="Unexpected application error"
          message="The page hit an unexpected error. Reload to recover safely."
          onRetry={() => {
            this.setState({ hasError: false });
            window.location.reload();
          }}
          onNavigateHome={() => this.setState({ hasError: false })}
        />
      );
    }
    return this.props.children;
  }
}
