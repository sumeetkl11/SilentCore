import { useEffect } from "react";
import { Navigate, Outlet, useLocation } from "react-router";
import { refreshAccessTokenOnce } from "../../shared/api/apiClient";
import { useAuthStore } from "../../shared/store/authStore";

interface LocationState {
  from?: { pathname?: string; search?: string };
}

const GUEST_PATHS = new Set(["/", "/login", "/register", "/forgot-password"]);

export function GuestRoute() {
  const accessToken = useAuthStore((s) => s.accessToken);
  const hasSession = useAuthStore((s) => s.hasSession);
  const location = useLocation();

  useEffect(() => {
    if (!accessToken && hasSession) {
      void refreshAccessTokenOnce();
    }
  }, [accessToken, hasSession]);

  if (accessToken) {
    const from = (location.state as LocationState | null)?.from;
    const candidate = from?.pathname;
    const safeTarget =
      candidate && candidate.startsWith("/") && !candidate.startsWith("//") && !GUEST_PATHS.has(candidate)
        ? `${candidate}${from.search ?? ""}`
        : "/monitors";
    return <Navigate to={safeTarget} replace />;
  }

  return <Outlet />;
}
