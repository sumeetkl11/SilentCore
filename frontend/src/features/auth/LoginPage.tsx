import { useState, type FormEvent } from "react";
import { Activity, AlertCircle, Eye, EyeOff } from "lucide-react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from "react-router";
import { ApiError, apiRequest } from "../../shared/api/apiClient";
import type { AuthSessionDto } from "../../shared/api/types";
import { useAuthStore } from "../../shared/store/authStore";

interface LocationState {
  from?: { pathname?: string; search?: string };
}

const OAUTH_ERRORS: Record<string, string> = {
  email_unverified: "Your OAuth provider account must have a primary verified email.",
  oauth_failed: "Social sign-in could not be completed. Please try again.",
  session_failed: "Could not restore OAuth session. Please sign in again.",
};

export function LoginPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const accessToken = useAuthStore((s) => s.accessToken);
  const setSession = useAuthStore((s) => s.setSession);

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);

  const providersQuery = useQuery({
    queryKey: ["auth", "oauth2", "providers"],
    queryFn: () => apiRequest<{ google: boolean; github: boolean }>("/api/v1/auth/oauth2/providers", { skipAuth: true }),
    staleTime: 300_000,
    retry: false,
  });

  const oauthError = OAUTH_ERRORS[searchParams.get("oauthError") ?? ""] ?? null;

  const from = (location.state as LocationState | null)?.from;
  const redirectTo = from?.pathname ? `${from.pathname}${from.search ?? ""}` : "/monitors";

  const loginMutation = useMutation({
    mutationFn: () =>
      apiRequest<AuthSessionDto>("/api/v1/auth/login", {
        method: "POST",
        body: { email: email.trim(), password },
        skipAuth: true,
      }),
    onSuccess: (session) => {
      setSession(session);
      navigate(redirectTo, { replace: true });
    },
  });

  if (accessToken) {
    return <Navigate to={redirectTo} replace />;
  }

  const apiErr = loginMutation.error instanceof ApiError ? loginMutation.error : null;
  const fieldErrors = apiErr?.fieldErrors ?? {};
  const generalError =
    loginMutation.error && Object.keys(fieldErrors).length === 0
      ? loginMutation.error.message
      : apiErr && Object.keys(fieldErrors).length > 0
        ? apiErr.problem?.detail
        : oauthError;

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    loginMutation.mutate();
  };

  return (
    <main className="flex min-h-dvh items-center justify-center bg-[var(--pg-bg)] px-4 py-12">
      <div className="pg-surface pg-enter w-full max-w-[400px] rounded-2xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6">
        <div className="mb-6 flex items-center gap-2.5">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
            <Activity className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-lg font-medium tracking-tight text-[var(--pg-text)]">
              Sign in to SilentCore
            </h1>
            <p className="text-xs text-[var(--pg-text-secondary)]">
              API uptime, schema drift, and keep-alive monitoring
            </p>
          </div>
        </div>

        {generalError ? (
          <div
            role="alert"
            className="mb-4 flex items-start gap-2 rounded-lg border border-red-500/35 bg-red-500/10 px-3 py-2.5 text-sm text-[var(--pg-danger)]"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            <span>{generalError}</span>
          </div>
        ) : null}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="space-y-1.5">
            <label htmlFor="login-email" className="block text-sm font-medium text-[var(--pg-text)]">
              Email
            </label>
            <input
              id="login-email"
              name="email"
              type="email"
              required
              autoComplete="email"
              autoCorrect="off"
              autoCapitalize="none"
              spellCheck={false}
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              aria-invalid={fieldErrors.email ? "true" : undefined}
              aria-describedby={fieldErrors.email ? "login-email-err" : undefined}
              className="min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)] placeholder:text-[var(--pg-text-muted)]"
              placeholder="you@example.com"
            />
            {fieldErrors.email ? (
              <p id="login-email-err" className="text-xs text-[var(--pg-danger)]">
                {fieldErrors.email}
              </p>
            ) : null}
          </div>

          <div className="space-y-1.5">
            <div className="flex items-center justify-between gap-2">
              <label
                htmlFor="login-password"
                className="block text-sm font-medium text-[var(--pg-text)]"
              >
                Password
              </label>
              <Link to="/forgot-password" className="text-xs font-medium text-[var(--pg-accent)] hover:underline">
                Forgot password?
              </Link>
            </div>
            <div className="relative">
              <input
                id="login-password"
                name="password"
                type={showPassword ? "text" : "password"}
                required
                minLength={8}
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                aria-invalid={fieldErrors.password ? "true" : undefined}
                aria-describedby={fieldErrors.password ? "login-password-err" : undefined}
                className="min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] pr-10 pl-3 text-sm text-[var(--pg-text)]"
              />
              <button
                type="button"
                aria-pressed={showPassword}
                aria-label={showPassword ? "Hide password" : "Show password"}
                onClick={() => setShowPassword((prev) => !prev)}
                className="absolute inset-y-0 right-0 flex w-10 items-center justify-center text-[var(--pg-text-muted)] hover:text-[var(--pg-text)]"
              >
                {showPassword ? (
                  <EyeOff className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                ) : (
                  <Eye className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                )}
              </button>
            </div>
            {fieldErrors.password ? (
              <p id="login-password-err" className="text-xs text-[var(--pg-danger)]">
                {fieldErrors.password}
              </p>
            ) : null}
          </div>

          <button
            type="submit"
            disabled={loginMutation.isPending}
            className="min-h-10 w-full rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] transition-opacity duration-150 hover:opacity-90 disabled:opacity-50"
          >
            {loginMutation.isPending ? "Signing in..." : "Sign in"}
          </button>
        </form>

        {providersQuery.data?.google || providersQuery.data?.github ? (
          <div className="mt-4 space-y-2 border-t border-[var(--pg-hairline)] pt-4">
            {providersQuery.data.google ? (
              <a
                href="/api/v1/auth/oauth2/authorization/google"
                className="flex min-h-10 w-full items-center justify-center rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-4 text-sm font-medium text-[var(--pg-text)] hover:border-[var(--pg-accent)]"
              >
                Continue with Google
              </a>
            ) : null}
            {providersQuery.data.github ? (
              <a
                href="/api/v1/auth/oauth2/authorization/github"
                className="flex min-h-10 w-full items-center justify-center rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-4 text-sm font-medium text-[var(--pg-text)] hover:border-[var(--pg-accent)]"
              >
                Continue with GitHub
              </a>
            ) : null}
          </div>
        ) : null}

        <p className="mt-5 text-center text-sm text-[var(--pg-text-secondary)]">
          New to SilentCore?{" "}
          <Link to="/register" state={location.state} className="font-medium text-[var(--pg-accent)] hover:underline">
            Create an account
          </Link>
        </p>
      </div>
    </main>
  );
}
