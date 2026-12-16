import { lazy, Suspense, useEffect } from "react";
import { createBrowserRouter, Navigate, Outlet, useLocation } from "react-router";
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
const ForgotPasswordPage = lazy(() =>
  import("./features/auth/ForgotPasswordPage").then((m) => ({ default: m.ForgotPasswordPage })),
);
const ResetPasswordPage = lazy(() =>
  import("./features/auth/ResetPasswordPage").then((m) => ({ default: m.ResetPasswordPage })),
);
const VerifyEmailPage = lazy(() =>
  import("./features/auth/VerifyEmailPage").then((m) => ({ default: m.VerifyEmailPage })),
);
const OAuthCallbackPage = lazy(() =>
  import("./features/auth/OAuthCallbackPage").then((m) => ({ default: m.OAuthCallbackPage })),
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
const AiAssistantPage = lazy(() =>
  import("./features/assistant/AiAssistantPage").then((m) => ({ default: m.AiAssistantPage })),
);
const SettingsPage = lazy(() =>
  import("./features/settings/SettingsPage").then((m) => ({ default: m.SettingsPage })),
);
const AcceptInvitePage = lazy(() =>
  import("./features/workspaces/AcceptInvitePage").then((m) => ({ default: m.AcceptInvitePage })),
);
const PublicStatusPage = lazy(() =>
  import("./features/public/PublicStatusPage").then((m) => ({ default: m.PublicStatusPage })),
);

const ROUTE_TITLES: ReadonlyArray<[RegExp, string, boolean]> = [
  [/^\/$/, "SilentCore — API Uptime, Keep-Alive & Schema Drift Monitor", true],
  [/^\/login$/, "Sign in | SilentCore", false],
  [/^\/register$/, "Create account | SilentCore", false],
  [/^\/forgot-password$/, "Recover Account | SilentCore", false],
  [/^\/reset-password$/, "Reset Password | SilentCore", false],
  [/^\/verify-email$/, "Verify Email | SilentCore", false],
  [/^\/auth\/callback$/, "Signing in | SilentCore", false],
  [/^\/privacy$/, "Privacy Policy | SilentCore", true],
  [/^\/terms$/, "Terms of Service | SilentCore", true],
  [/^\/security$/, "Security Overview | SilentCore", true],
  [/^\/monitors$/, "Monitors | SilentCore", false],
  [/^\/monitors\/[^/]+$/, "Monitor Details | SilentCore", false],
  [/^\/incidents$/, "Incidents | SilentCore", false],
  [/^\/incidents\/[^/]+$/, "Incident Details | SilentCore", false],
  [/^\/alerts$/, "Alert Channels | SilentCore", false],
  [/^\/chaos$/, "Chaos Simulator | SilentCore", false],
  [/^\/assistant$/, "AI Assistant | SilentCore", false],
  [/^\/settings$/, "Settings | SilentCore", false],
  [/^\/ai-usage$/, "Settings | SilentCore", false],
  [/^\/invite\/[^/]+$/, "Workspace Invite | SilentCore", false],
  [/^\/status\/[^/]+$/, "Service Status | SilentCore", true],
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
    document.title = matched ? matched[1] : "Not Found | SilentCore";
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
          { path: "/forgot-password", element: <ForgotPasswordPage /> },
        ],
      },
      { path: "/reset-password", element: <ResetPasswordPage /> },
      { path: "/verify-email", element: <VerifyEmailPage /> },
      { path: "/auth/callback", element: <OAuthCallbackPage /> },
      { path: "/invite/:token", element: <AcceptInvitePage /> },
      { path: "/status/:slug", element: <PublicStatusPage /> },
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
              { path: "assistant", element: <AiAssistantPage /> },
              { path: "settings", element: <SettingsPage /> },
              { path: "ai-usage", element: <Navigate to="/settings?tab=ai-usage" replace /> },
            ],
          },
        ],
      },
      { path: "*", element: <NotFoundPage /> },
    ],
  },
]);
