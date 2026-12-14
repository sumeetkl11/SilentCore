import { lazy, Suspense, useEffect } from "react";
import { createBrowserRouter, Outlet, useLocation } from "react-router";
import { GuestRoute } from "./features/auth/GuestRoute";
import { ProtectedRoute } from "./features/auth/ProtectedRoute";
import { trackPageView } from "./shared/analytics/ga4";
import { AppErrorBoundary, CrashBoundary } from "./shared/ui/AppErrorBoundary";
import { AppShell } from "./shared/ui/AppShell";
import { CookieConsentBanner } from "./shared/ui/CookieConsentBanner";
import { NotFoundPage } from "./shared/ui/NotFoundPage";
import { SkeletonCard } from "./shared/ui/SkeletonCard";

const LandingPitchPage = lazy(() =>
  import("./features/public/LandingPitchPage").then((m) => ({ default: m.LandingPitchPage })),
);
const LegalPage = lazy(() =>
  import("./features/public/LegalPages").then((m) => ({ default: m.LegalPage })),
);
const LoginPage = lazy(() =>
  import("./features/auth/LoginPage").then((m) => ({ default: m.LoginPage })),
);
const RegisterPage = lazy(() =>
  import("./features/auth/RegisterPage").then((m) => ({ default: m.RegisterPage })),
);
const MonitorsPage = lazy(() =>
  import("./features/monitors/MonitorsPage").then((m) => ({ default: m.MonitorsPage })),
);
const MonitorDetailPage = lazy(() =>
  import("./features/monitors/MonitorDetailPage").then((m) => ({ default: m.MonitorDetailPage })),
);
const IncidentsPage = lazy(() =>
  import("./features/incidents/IncidentsPage").then((m) => ({ default: m.IncidentsPage })),
);
const IncidentDetailPage = lazy(() =>
  import("./features/incidents/IncidentDetailPage").then((m) => ({ default: m.IncidentDetailPage })),
);
const AlertChannelsPage = lazy(() =>
  import("./features/alerts/AlertChannelsPage").then((m) => ({ default: m.AlertChannelsPage })),
);
const ChaosSimulatorPage = lazy(() =>
  import("./features/chaos/ChaosSimulatorPage").then((m) => ({ default: m.ChaosSimulatorPage })),
);
const AiObservabilityPage = lazy(() =>
  import("./features/ai-usage/AiObservabilityPage").then((m) => ({ default: m.AiObservabilityPage })),
);

const ROUTE_TITLES: ReadonlyArray<[RegExp, string, boolean]> = [
  [/^\/$/, "PulseGuard — API Uptime, Keep-Alive & Schema Drift Monitor", true],
  [/^\/login$/, "Sign in | PulseGuard", false],
  [/^\/register$/, "Create account | PulseGuard", false],
  [/^\/privacy$/, "Privacy Policy | PulseGuard", true],
  [/^\/terms$/, "Terms of Service | PulseGuard", true],
  [/^\/security$/, "Security Overview | PulseGuard", true],
  [/^\/monitors$/, "Monitors | PulseGuard", false],
  [/^\/monitors\/[^/]+$/, "Monitor Details | PulseGuard", false],
  [/^\/incidents$/, "Incidents | PulseGuard", false],
  [/^\/incidents\/[^/]+$/, "Incident Details | PulseGuard", false],
  [/^\/alerts$/, "Alert Channels | PulseGuard", false],
  [/^\/chaos$/, "Chaos Simulator | PulseGuard", false],
  [/^\/ai-usage$/, "AI Usage | PulseGuard", false],
];

function syncRobotsMeta(indexable: boolean): void {
  let meta = document.querySelector('meta[name="robots"]');
  if (!meta) {
    meta = document.createElement("meta");
    meta.setAttribute("name", "robots");
    document.head.appendChild(meta);
  }
  meta.setAttribute("content", indexable ? "index, follow" : "noindex, nofollow");
}

function RootLayout() {
  const location = useLocation();
  const routeKey = `${location.pathname}${location.search}`;

  useEffect(() => {
    const matched = ROUTE_TITLES.find(([pattern]) => pattern.test(location.pathname));
    document.title = matched ? matched[1] : "Not Found | PulseGuard";
    syncRobotsMeta(matched ? matched[2] : false);
    trackPageView(routeKey);
  }, [location.pathname, routeKey]);

  return (
    <CrashBoundary resetKey={routeKey}>
      <Suspense fallback={<div className="mx-auto max-w-4xl p-6"><SkeletonCard count={3} /></div>}>
        <Outlet />
      </Suspense>
      <CookieConsentBanner />
    </CrashBoundary>
  );
}

export const router = createBrowserRouter([
  {
    element: <RootLayout />,
    errorElement: <AppErrorBoundary />,
    children: [
      {
        element: <GuestRoute />,
        children: [
          { path: "/", element: <LandingPitchPage /> },
          { path: "/login", element: <LoginPage /> },
          { path: "/register", element: <RegisterPage /> },
        ],
      },
      { path: "/privacy", element: <LegalPage section="privacy" /> },
      { path: "/terms", element: <LegalPage section="terms" /> },
      { path: "/security", element: <LegalPage section="security" /> },
      {
        element: <ProtectedRoute />,
        children: [
          {
            element: <AppShell />,
            errorElement: <AppErrorBoundary />,
            children: [
              { path: "monitors", element: <MonitorsPage /> },
              { path: "monitors/:id", element: <MonitorDetailPage /> },
              { path: "incidents", element: <IncidentsPage /> },
              { path: "incidents/:id", element: <IncidentDetailPage /> },
              { path: "alerts", element: <AlertChannelsPage /> },
              { path: "chaos", element: <ChaosSimulatorPage /> },
              { path: "ai-usage", element: <AiObservabilityPage /> },
            ],
          },
        ],
      },
      { path: "*", element: <NotFoundPage /> },
    ],
  },
]);
