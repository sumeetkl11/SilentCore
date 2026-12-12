import { useState, type FormEvent } from "react";
import { Activity, AlertCircle, Eye, EyeOff } from "lucide-react";
import { useMutation } from "@tanstack/react-query";
import { Link, Navigate, useLocation, useNavigate } from "react-router";
import { ApiError, apiRequest } from "../../shared/api/apiClient";
import type { AuthSessionDto } from "../../shared/api/types";
import { useAuthStore } from "../../shared/store/authStore";
import { useUiStore } from "../../shared/store/uiStore";

export function RegisterPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const accessToken = useAuthStore((s) => s.accessToken);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const setSession = useAuthStore((s) => s.setSession);
  const pushToast = useUiStore((s) => s.pushToast);

  const [displayName, setDisplayName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);

  const registerMutation = useMutation({
    mutationFn: () =>
      apiRequest<AuthSessionDto>("/api/v1/auth/register", {
        method: "POST",
        body: {
          displayName: displayName.trim(),
          email: email.trim(),
          password,
        },
        skipAuth: true,
      }),
    onSuccess: (session) => {
      setSession(session);
      pushToast("success", "Account created");
      navigate("/monitors", { replace: true });
    },
  });

  if (accessToken || refreshToken) {
    return <Navigate to="/monitors" replace />;
  }

  const apiErr = registerMutation.error instanceof ApiError ? registerMutation.error : null;
  const fieldErrors = apiErr?.fieldErrors ?? {};
  const generalError =
    registerMutation.error && Object.keys(fieldErrors).length === 0
      ? registerMutation.error.message
      : apiErr && Object.keys(fieldErrors).length > 0
        ? apiErr.problem?.detail
        : null;

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    registerMutation.mutate();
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
              Create your account
            </h1>
            <p className="text-xs text-[var(--pg-text-secondary)]">
              Set up personal uptime and schema drift monitoring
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
            <label htmlFor="reg-name" className="block text-sm font-medium text-[var(--pg-text)]">
              Display name
            </label>
            <input
              id="reg-name"
              name="displayName"
              type="text"
              required
              minLength={2}
              maxLength={80}
              autoComplete="name"
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              aria-invalid={fieldErrors.displayName ? "true" : undefined}
              aria-describedby={fieldErrors.displayName ? "reg-name-err" : undefined}
              className="min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)] placeholder:text-[var(--pg-text-muted)]"
              placeholder="Alex Rivera"
            />
            {fieldErrors.displayName ? (
              <p id="reg-name-err" className="text-xs text-[var(--pg-danger)]">
                {fieldErrors.displayName}
              </p>
            ) : null}
          </div>

          <div className="space-y-1.5">
            <label htmlFor="reg-email" className="block text-sm font-medium text-[var(--pg-text)]">
              Email
            </label>
            <input
              id="reg-email"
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
              aria-describedby={fieldErrors.email ? "reg-email-err" : undefined}
              className="min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)] placeholder:text-[var(--pg-text-muted)]"
              placeholder="you@example.com"
            />
            {fieldErrors.email ? (
              <p id="reg-email-err" className="text-xs text-[var(--pg-danger)]">
                {fieldErrors.email}
              </p>
            ) : null}
          </div>

          <div className="space-y-1.5">
            <label
              htmlFor="reg-password"
              className="block text-sm font-medium text-[var(--pg-text)]"
            >
              Password
            </label>
            <div className="relative">
              <input
                id="reg-password"
                name="password"
                type={showPassword ? "text" : "password"}
                required
                minLength={8}
                maxLength={72}
                autoComplete="new-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                aria-invalid={fieldErrors.password ? "true" : undefined}
                aria-describedby={fieldErrors.password ? "reg-password-err" : "reg-password-hint"}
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
            <p id="reg-password-hint" className="text-xs text-[var(--pg-text-muted)]">
              At least 8 characters.
            </p>
            {fieldErrors.password ? (
              <p id="reg-password-err" className="text-xs text-[var(--pg-danger)]">
                {fieldErrors.password}
              </p>
            ) : null}
          </div>

          <button
            type="submit"
            disabled={registerMutation.isPending}
            className="min-h-10 w-full rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] transition-opacity duration-150 hover:opacity-90 disabled:opacity-50"
          >
            {registerMutation.isPending ? "Creating account..." : "Create account"}
          </button>
        </form>

        <p className="mt-5 text-center text-sm text-[var(--pg-text-secondary)]">
          Already have an account?{" "}
          <Link to="/login" state={location.state} className="font-medium text-[var(--pg-accent)] hover:underline">
            Sign in
          </Link>
        </p>
      </div>
    </main>
  );
}
