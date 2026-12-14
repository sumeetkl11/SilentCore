import { Activity, ArrowRight, BellRing, FlaskConical, ShieldCheck, Zap } from "lucide-react";
import { Link } from "react-router";
import { GlobalFooter } from "../../shared/ui/GlobalFooter";
import { ThemeToggle } from "../../shared/ui/ThemeToggle";

const HIGHLIGHTS = [
  {
    title: "10-Minute Keep-Alive",
    body: "Prevent free-tier Render and Railway backends from sleeping while monitoring real HTTP health.",
    Icon: Zap,
  },
  {
    title: "Zero-PII Schema Drift",
    body: "Learn structural JSON AST baselines from 2xx responses without storing sensitive payload values.",
    Icon: ShieldCheck,
  },
  {
    title: "Interactive Chaos Studio",
    body: "Simulate HTTP 500s, latency spikes, and breaking schema mutations to verify alerts end to end.",
    Icon: FlaskConical,
  },
  {
    title: "Cooldown-Safe Alerts",
    body: "Route downtime, drift, and TLS expiry notifications to email or webhooks without alert storms.",
    Icon: BellRing,
  },
] as const;

export function LandingPitchPage() {
  return (
    <div className="flex min-h-dvh flex-col bg-[var(--pg-bg)] text-[var(--pg-text)]">
      <header className="border-b border-[var(--pg-hairline)] bg-[var(--pg-bg)]/95 px-4 py-3 lg:px-8">
        <div className="mx-auto flex max-w-[1120px] flex-wrap items-center justify-between gap-3">
          <Link to="/" className="flex items-center gap-2 text-base font-medium tracking-tight">
            <Activity className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
            <span>PulseGuard</span>
          </Link>
          <div className="flex items-center gap-3">
            <ThemeToggle />
            <Link
              to="/login"
              className="inline-flex min-h-9 items-center rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-3.5 text-sm font-medium hover:bg-[var(--pg-raised)]"
            >
              Sign in
            </Link>
            <Link
              to="/register"
              className="inline-flex min-h-9 items-center rounded-lg bg-[var(--pg-accent)] px-3.5 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90"
            >
              Get started
            </Link>
          </div>
        </div>
      </header>

      <main className="mx-auto w-full max-w-[1120px] flex-1 space-y-12 px-4 py-12 lg:px-8 lg:py-16">
        <section className="pg-enter max-w-2xl space-y-5">
          <span className="inline-flex items-center gap-1.5 rounded-full border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-3 py-1 text-xs font-medium text-[var(--pg-accent)]">
            API Uptime · Keep-Alive · Schema Drift
          </span>
          <h1 className="text-3xl font-medium tracking-tight sm:text-4xl">
            Catch silent API schema breaks before your frontend does.
          </h1>
          <p className="text-base leading-relaxed text-[var(--pg-text-secondary)]">
            PulseGuard pairs scheduled HTTP availability checks and 10-minute free-tier keep-alive
            pings with zero-PII JSON contract drift detection and an isolated Chaos Simulator.
          </p>
          <div className="flex flex-wrap items-center gap-3 pt-1">
            <Link
              to="/register"
              className="inline-flex min-h-10 items-center gap-2 rounded-lg bg-[var(--pg-accent)] px-5 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90"
            >
              <span>Get started free</span>
              <ArrowRight className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
            </Link>
            <Link
              to="/login"
              className="inline-flex min-h-10 items-center rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-5 text-sm font-medium hover:bg-[var(--pg-raised)]"
            >
              Sign in to dashboard
            </Link>
          </div>
        </section>

        <section aria-label="Core capabilities" className="grid gap-4 sm:grid-cols-2">
          {HIGHLIGHTS.map(({ title, body, Icon }) => (
            <article
              key={title}
              className="pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5"
            >
              <div className="mb-3 flex h-9 w-9 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
                <Icon className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              </div>
              <h2 className="text-base font-medium">{title}</h2>
              <p className="mt-1.5 text-sm leading-relaxed text-[var(--pg-text-secondary)]">{body}</p>
            </article>
          ))}
        </section>

        <section className="pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6">
          <h2 className="text-base font-medium">Verify in 60 seconds with Chaos Studio</h2>
          <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
            Create an account, pair your Vercel + Render endpoints or launch the built-in Chaos
            target, lock a 5-check JSON baseline, and inject a breaking field change on demand.
          </p>
        </section>
      </main>

      <GlobalFooter />
    </div>
  );
}
