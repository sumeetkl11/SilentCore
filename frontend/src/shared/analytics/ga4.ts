export type CookieConsentChoice = "accepted" | "declined" | null;

const CONSENT_KEY = "pg-cookie-consent";
export const CONSENT_EVENT = "pg-consent-change";
export const OPEN_COOKIE_SETTINGS_EVENT = "pg-open-cookie-settings";

declare global {
  interface Window {
    dataLayer?: unknown[];
    gtag?: (...args: unknown[]) => void;
    [key: `ga-disable-${string}`]: boolean | undefined;
  }
}

let initialized = false;
let memoryConsent: CookieConsentChoice = null;

export function getMeasurementId(): string {
  return String(import.meta.env.VITE_GA_MEASUREMENT_ID ?? "").trim();
}

export function getCookieConsent(): CookieConsentChoice {
  try {
    const raw = localStorage.getItem(CONSENT_KEY);
    if (raw === "accepted" || raw === "declined") {
      memoryConsent = raw;
      return raw;
    }
  } catch {
    // Ignore storage restriction errors and fall back to session state.
  }
  return memoryConsent;
}

export function setCookieConsent(choice: Exclude<CookieConsentChoice, null>): void {
  memoryConsent = choice;
  try {
    localStorage.setItem(CONSENT_KEY, choice);
  } catch {
    // Ignore storage restriction errors.
  }

  const id = getMeasurementId();
  if (id && typeof window !== "undefined") {
    window[`ga-disable-${id}`] = choice !== "accepted";
  }

  if (choice === "accepted") {
    initGa4();
    if (typeof window !== "undefined") {
      trackPageView(window.location.pathname + window.location.search);
    }
  }

  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent(CONSENT_EVENT, { detail: choice }));
  }
}

export function initGa4(): void {
  const id = getMeasurementId();
  if (!id || getCookieConsent() !== "accepted" || initialized || typeof document === "undefined") {
    return;
  }
  if (Array.from(document.scripts).some((scriptEl) => scriptEl.dataset.pgGa4 === id)) {
    initialized = true;
    return;
  }

  window[`ga-disable-${id}`] = false;
  window.dataLayer = window.dataLayer ?? [];
  window.gtag = function gtag() {
    // gtag.js expects Arguments objects in dataLayer rather than plain Arrays.
    // eslint-disable-next-line prefer-rest-params
    window.dataLayer?.push(arguments);
  };
  window.gtag("js", new Date());
  window.gtag("config", id, { send_page_view: false, anonymize_ip: true });

  const script = document.createElement("script");
  script.async = true;
  script.src = `https://www.googletagmanager.com/gtag/js?id=${encodeURIComponent(id)}`;
  script.dataset.pgGa4 = id;
  document.head.appendChild(script);
  initialized = true;
}

export function trackPageView(path: string): void {
  const id = getMeasurementId();
  if (!id || getCookieConsent() !== "accepted") return;
  initGa4();
  window.gtag?.("event", "page_view", {
    page_path: path,
    page_title: typeof document !== "undefined" ? document.title : "",
  });
}

export function trackEvent(name: string, params?: Record<string, string | number | boolean>): void {
  const id = getMeasurementId();
  if (!id || getCookieConsent() !== "accepted") return;
  initGa4();
  window.gtag?.("event", name, params ?? {});
}
