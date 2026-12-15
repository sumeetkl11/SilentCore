import { getCookieConsent } from "./ga4";

const REPORT_URL = (import.meta.env.VITE_CRASH_REPORT_URL as string | undefined)?.trim() || "";

export function reportClientError(error: unknown, source = "ui"): void {
  if (!REPORT_URL || getCookieConsent() !== "accepted") return;
  const message = error instanceof Error ? error.message : String(error ?? "Unknown error");
  const payload = JSON.stringify({
    app: "silentcore-web",
    source,
    message: message.slice(0, 300),
    path: window.location.pathname,
    ts: new Date().toISOString(),
  });
  try {
    if (navigator.sendBeacon) {
      navigator.sendBeacon(REPORT_URL, new Blob([payload], { type: "application/json" }));
    } else {
      void fetch(REPORT_URL, { method: "POST", body: payload, headers: { "Content-Type": "application/json" }, keepalive: true });
    }
  } catch {
    // Fail open: telemetry never interrupts UI
  }
}
