import { useEffect, useState } from "react";
import { Navigate, Outlet, useLocation } from "react-router";
import { refreshAccessTokenOnce } from "../../shared/api/apiClient";
import { useAuthStore } from "../../shared/store/authStore";

export function ProtectedRoute() {
  const accessToken = useAuthStore((s) => s.accessToken);
  const location = useLocation();
  const [checking, setChecking] = useState(!accessToken);

  useEffect(() => {
    if (accessToken) {
      setChecking(false);
      return;
    }
    let active = true;
    setChecking(true);
    void refreshAccessTokenOnce().finally(() => {
      if (active) setChecking(false);
    });
    return () => {
      active = false;
    };
  }, [accessToken]);

  if (accessToken) {
    return <Outlet />;
  }

  if (checking) {
    return (
      <div className="flex min-h-dvh items-center justify-center bg-[var(--pg-bg)] text-sm text-[var(--pg-text-secondary)]">
        Restoring session...
      </div>
    );
  }

  return <Navigate to="/login" replace state={{ from: location }} />;
}
