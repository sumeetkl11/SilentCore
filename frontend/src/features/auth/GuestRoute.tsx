import { Navigate, Outlet, useLocation } from "react-router";
import { useAuthStore } from "../../shared/store/authStore";

interface LocationState {
  from?: { pathname?: string; search?: string };
}

const GUEST_PATHS = new Set(["/", "/login", "/register"]);

export function GuestRoute() {
  const accessToken = useAuthStore((s) => s.accessToken);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const location = useLocation();

  if (accessToken || refreshToken) {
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
