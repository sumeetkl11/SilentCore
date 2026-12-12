import { Navigate, createBrowserRouter } from "react-router";
import { AlertChannelsPage } from "./features/alerts/AlertChannelsPage";
import { AiObservabilityPage } from "./features/ai-usage/AiObservabilityPage";
import { LoginPage } from "./features/auth/LoginPage";
import { ProtectedRoute } from "./features/auth/ProtectedRoute";
import { RegisterPage } from "./features/auth/RegisterPage";
import { ChaosSimulatorPage } from "./features/chaos/ChaosSimulatorPage";
import { IncidentDetailPage } from "./features/incidents/IncidentDetailPage";
import { IncidentsPage } from "./features/incidents/IncidentsPage";
import { MonitorDetailPage } from "./features/monitors/MonitorDetailPage";
import { MonitorsPage } from "./features/monitors/MonitorsPage";
import { AppShell } from "./shared/ui/AppShell";

export const router = createBrowserRouter([
  {
    path: "/login",
    element: <LoginPage />,
  },
  {
    path: "/register",
    element: <RegisterPage />,
  },
  {
    element: <ProtectedRoute />,
    children: [
      {
        path: "/",
        element: <AppShell />,
        children: [
          { index: true, element: <Navigate to="/monitors" replace /> },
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
  {
    path: "*",
    element: <Navigate to="/monitors" replace />,
  },
]);
