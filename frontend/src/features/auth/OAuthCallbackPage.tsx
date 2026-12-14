import { useEffect } from "react";
import { useNavigate } from "react-router";
import { apiRequest, refreshAccessTokenOnce } from "../../shared/api/apiClient";
import type { UserDto } from "../../shared/api/types";
import { useAuthStore } from "../../shared/store/authStore";

export function OAuthCallbackPage() {
  const navigate = useNavigate();
  const setSession = useAuthStore((s) => s.setSession);

  useEffect(() => {
    let active = true;
    (async () => {
      const accessToken = await refreshAccessTokenOnce();
      if (!active) return;
      if (!accessToken) {
        navigate("/login?oauthError=session_failed", { replace: true });
        return;
      }
      try {
        const user = await apiRequest<UserDto>("/api/v1/auth/me");
        if (!active) return;
        setSession({ accessToken, expiresInSeconds: 900, user });
        navigate("/monitors", { replace: true });
      } catch {
        if (active) navigate("/login?oauthError=session_failed", { replace: true });
      }
    })();
    return () => { active = false; };
  }, [navigate, setSession]);

  return (
    <main className="flex min-h-dvh items-center justify-center bg-[var(--pg-bg)] px-4 text-sm text-[var(--pg-text-secondary)]">
      Completing sign-in...
    </main>
  );
}
