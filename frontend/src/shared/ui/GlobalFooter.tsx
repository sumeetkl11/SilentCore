import { Link } from "react-router";
import { OPEN_COOKIE_SETTINGS_EVENT } from "../analytics/ga4";

export function GlobalFooter() {
  const openCookieSettings = () => {
    window.dispatchEvent(new CustomEvent(OPEN_COOKIE_SETTINGS_EVENT));
  };

  return (
    <footer className="border-t border-[var(--pg-hairline)] bg-[var(--pg-bg)] px-4 py-5 text-xs text-[var(--pg-text-muted)] lg:px-8">
      <div className="mx-auto flex max-w-[1240px] flex-wrap items-center justify-between gap-3">
        <p>© {new Date().getFullYear()} PulseGuard · API Uptime, Keep-Alive &amp; Schema Drift Monitor</p>
        <nav aria-label="Legal and support" className="flex flex-wrap items-center gap-4">
          <Link to="/privacy" className="hover:text-[var(--pg-text)]">
            Privacy
          </Link>
          <Link to="/terms" className="hover:text-[var(--pg-text)]">
            Terms
          </Link>
          <Link to="/security" className="hover:text-[var(--pg-text)]">
            Security
          </Link>
          <button
            type="button"
            onClick={openCookieSettings}
            className="hover:text-[var(--pg-text)]"
          >
            Cookie settings
          </button>
        </nav>
      </div>
    </footer>
  );
}
