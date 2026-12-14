import { useEffect, useState } from "react";
import { Cookie } from "lucide-react";
import { Link } from "react-router";
import {
  CONSENT_EVENT,
  OPEN_COOKIE_SETTINGS_EVENT,
  getCookieConsent,
  setCookieConsent,
  type CookieConsentChoice,
} from "../analytics/ga4";

export function CookieConsentBanner() {
  const [choice, setChoice] = useState<CookieConsentChoice>(() => getCookieConsent());
  const [open, setOpen] = useState<boolean>(() => getCookieConsent() === null);

  useEffect(() => {
    const onOpen = () => setOpen(true);
    const onConsent = () => {
      const latest = getCookieConsent();
      setChoice(latest);
      if (latest !== null) setOpen(false);
    };
    window.addEventListener(OPEN_COOKIE_SETTINGS_EVENT, onOpen);
    window.addEventListener(CONSENT_EVENT, onConsent);
    return () => {
      window.removeEventListener(OPEN_COOKIE_SETTINGS_EVENT, onOpen);
      window.removeEventListener(CONSENT_EVENT, onConsent);
    };
  }, []);

  if (!open) return null;

  const choose = (next: Exclude<CookieConsentChoice, null>) => {
    setCookieConsent(next);
    setChoice(next);
    setOpen(false);
  };

  return (
    <aside
      aria-label="Cookie preferences"
      className="fixed right-4 bottom-4 left-4 z-50 mx-auto max-w-2xl rounded-2xl border border-[var(--pg-border-strong)] bg-[var(--pg-card)] p-4 shadow-xl"
    >
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-start gap-2.5 text-xs leading-relaxed text-[var(--pg-text-secondary)]">
          <Cookie className="mt-0.5 h-4 w-4 shrink-0 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
          <p>
            PulseGuard uses essential storage for authentication and theme preferences. Optional analytics (GA4) only loads if you opt in.{" "}
            <Link to="/privacy" className="font-medium text-[var(--pg-accent)] hover:underline">
              Privacy policy
            </Link>
            {choice ? ` (Current: ${choice === "accepted" ? "Analytics enabled" : "Essential only"})` : ""}
          </p>
        </div>
        <div className="flex shrink-0 flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => choose("declined")}
            className="min-h-9 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-3 text-xs font-medium text-[var(--pg-text)] hover:opacity-90"
          >
            Essential only
          </button>
          <button
            type="button"
            onClick={() => choose("accepted")}
            className="min-h-9 rounded-lg bg-[var(--pg-accent)] px-3 text-xs font-medium text-[var(--pg-accent-ink)] hover:opacity-90"
          >
            Accept analytics
          </button>
        </div>
      </div>
    </aside>
  );
}
