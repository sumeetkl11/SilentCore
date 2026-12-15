import { Activity, ArrowLeft } from "lucide-react";
import { Link } from "react-router";
import { GlobalFooter } from "../../shared/ui/GlobalFooter";
import { ThemeToggle } from "../../shared/ui/ThemeToggle";

export type LegalSection = "privacy" | "terms" | "security";

const LEGAL_CONTENT: Record<
  LegalSection,
  { title: string; updated: string; items: ReadonlyArray<{ heading: string; body: string }> }
> = {
  privacy: {
    title: "Privacy Policy",
    updated: "December 2026",
    items: [
      {
        heading: "Account and monitor data",
        body: "SilentCore stores your account email, display name, configured monitor URLs, and encrypted custom request headers solely to execute scheduled uptime and drift checks.",
      },
      {
        heading: "Zero-PII schema baselines",
        body: "Schema drift detection infers structural JSON types and field paths only. Raw HTTP response bodies and field values are stripped before persistence and AI explanation calls.",
      },
      {
        heading: "Opt-in analytics",
        body: "Essential browser storage preserves authentication and theme preference. Optional Google Analytics (GA4) remains completely disabled unless you accept analytics in Cookie settings.",
      },
    ],
  },
  terms: {
    title: "Terms of Service",
    updated: "December 2026",
    items: [
      {
        heading: "Authorized endpoints only",
        body: "You may monitor only public endpoints that you own or have explicit permission to probe. Automated probing against private networks or restricted targets is prohibited.",
      },
      {
        heading: "Fair use & availability",
        body: "SilentCore is provided on an as-is basis during Phase A without a commercial uptime SLA. We reserve the right to enforce per-user monitor quotas to protect shared infrastructure.",
      },
      {
        heading: "Account responsibility",
        body: "Keep your credentials and webhook destinations secure. You can pause or delete monitors and alert channels at any time from the dashboard.",
      },
    ],
  },
  security: {
    title: "Security Overview",
    updated: "December 2026",
    items: [
      {
        heading: "Credential and header protection",
        body: "Passwords are hashed with BCrypt (cost 12). Custom monitor headers are encrypted at rest using AES-256-GCM and never echoed back in API responses.",
      },
      {
        heading: "SSRF and egress hardening",
        body: "Target URLs are validated against private IP ranges, loopback addresses, and link-local metadata endpoints prior to outbound probe execution.",
      },
      {
        heading: "Vulnerability disclosure",
        body: "Please report security issues responsibly via the contact listed in /.well-known/security.txt (security@silentcore.dev).",
      },
    ],
  },
};

export function LegalPage({ section }: { section: LegalSection }) {
  const doc = LEGAL_CONTENT[section];

  return (
    <div className="flex min-h-dvh flex-col bg-[var(--pg-bg)] text-[var(--pg-text)]">
      <header className="border-b border-[var(--pg-hairline)] bg-[var(--pg-bg)]/95 px-4 py-3 lg:px-8">
        <div className="mx-auto flex max-w-[880px] items-center justify-between gap-3">
          <Link to="/" className="flex items-center gap-2 text-base font-medium tracking-tight">
            <Activity className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
            <span>SilentCore</span>
          </Link>
          <div className="flex items-center gap-3">
            <ThemeToggle />
            <Link
              to="/"
              className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-3 text-xs font-medium hover:bg-[var(--pg-raised)]"
            >
              <ArrowLeft className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
              <span>Back</span>
            </Link>
          </div>
        </div>
      </header>

      <main className="mx-auto w-full max-w-[880px] flex-1 space-y-6 px-4 py-10 lg:px-8">
        <div className="space-y-1">
          <h1 className="text-2xl font-medium tracking-tight">{doc.title}</h1>
          <p className="text-xs text-[var(--pg-text-muted)]">Last updated: {doc.updated}</p>
        </div>
        <div className="space-y-4">
          {doc.items.map((item) => (
            <section
              key={item.heading}
              className="pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5"
            >
              <h2 className="text-base font-medium">{item.heading}</h2>
              <p className="mt-1.5 text-sm leading-relaxed text-[var(--pg-text-secondary)]">
                {item.body}
              </p>
            </section>
          ))}
        </div>
      </main>

      <GlobalFooter />
    </div>
  );
}
