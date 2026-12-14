import { ArrowLeft, SearchX } from "lucide-react";
import { Link } from "react-router";
import { GlobalFooter } from "./GlobalFooter";

export function NotFoundPage() {
  return (
    <div className="flex min-h-dvh flex-col bg-[var(--pg-bg)] text-[var(--pg-text)]">
      <main className="flex flex-1 items-center justify-center px-4 py-12">
        <div className="pg-surface w-full max-w-md space-y-4 rounded-2xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
              <SearchX className="h-5 w-5" strokeWidth={1.5} aria-hidden="true" />
            </div>
            <span className="rounded-md border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-2 py-0.5 font-mono text-xs text-[var(--pg-text-secondary)]">
              404 Not Found
            </span>
          </div>
          <div className="space-y-1.5">
            <h1 className="text-xl font-medium tracking-tight">Page not found</h1>
            <p className="text-sm text-[var(--pg-text-secondary)]">
              The route you requested does not exist or may have moved.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-3 pt-1">
            <Link
              to="/"
              className="inline-flex min-h-9 items-center gap-2 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90"
            >
              <ArrowLeft className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              <span>Go home</span>
            </Link>
            <Link
              to="/monitors"
              className="inline-flex min-h-9 items-center rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-4 text-sm font-medium hover:opacity-90"
            >
              Open monitors
            </Link>
          </div>
        </div>
      </main>
      <GlobalFooter />
    </div>
  );
}
