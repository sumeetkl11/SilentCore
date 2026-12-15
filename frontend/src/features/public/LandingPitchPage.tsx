import { ArrowRight, BellRing, FlaskConical, ShieldCheck, Zap } from "lucide-react";
import { Link } from "react-router";
import { GlobalFooter } from "../../shared/ui/GlobalFooter";
import { ThemeToggle } from "../../shared/ui/ThemeToggle";
import { LandingProductPreview } from "./LandingProductPreview";

const HIGHLIGHTS = [
  {
    title: "10-Minute Keep-Alive",
    body: "Prevent free-tier Render and Vercel services from sleeping while monitoring real HTTP health.",
    Icon: Zap,
  },
  {
    title: "Zero-PII Schema Drift",
    body: "Learn structural JSON AST baselines from 2xx responses without storing sensitive payload values.",
    Icon: ShieldCheck,
  },
  {
    title: "Interactive Chaos Studio",
    body: "Simulate HTTP 500s, latency spikes, and breaking schema changes to verify alerts in 60 seconds.",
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
        <div className="mx-auto flex max-w-[1160px] flex-wrap items-center justify-between gap-3">
          <Link to="/" className="flex items-center gap-2 text-base font-medium tracking-tight">
            <span className="h-2.5 w-2.5 rounded-full bg-[var(--pg-ok)]" aria-hidden="true" />
            <span>PulseGuard</span>
          </Link>
          <div className="flex items-center gap-3">
            <ThemeToggle />
            <Link to="/login" className="text-sm font-medium text-[var(--pg-text-secondary)] hover:text-[var(--pg-text)]">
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

      <main className="mx-auto w-full max-w-[1160px] flex-1 space-y-14 px-4 py-10 lg:px-8 lg:py-14">
        <section className="pg-enter grid items-center gap-8 lg:grid-cols-12">
          <div className="space-y-5 lg:col-span-5">
            <p className="font-mono text-xs font-medium text-[var(--pg-ok)]">
              API uptime · 10m keep-alive · zero-PII drift
            </p>
            <h1 className="pg-display-title font-medium tracking-tight">
              Keep free-tier APIs awake and catch silent schema breaks
            </h1>
            <p className="text-base leading-relaxed text-[var(--pg-text-secondary)]">
              PulseGuard pairs scheduled availability checks and 10-minute keep-alive pings with
              structural JSON contract detection and an isolated Chaos Studio for beginners.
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
                Sign in
              </Link>
            </div>
          </div>

          <div className="lg:col-span-7">
            <LandingProductPreview />
          </div>
        </section>

        <section aria-label="Core capabilities" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {HIGHLIGHTS.map(({ title, body, Icon }) => (
            <article
              key={title}
              className="pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5"
            >
              <div className="mb-3 flex h-8 w-8 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
                <Icon className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              </div>
              <h2 className="text-sm font-medium">{title}</h2>
              <p className="mt-1.5 text-xs leading-relaxed text-[var(--pg-text-secondary)]">{body}</p>
            </article>
          ))}
        </section>
      </main>

      <GlobalFooter />
    </div>
  );
}
