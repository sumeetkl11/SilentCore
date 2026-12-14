import { useState, type FormEvent } from "react";
import { AlertCircle, KeyRound } from "lucide-react";
import { useMutation } from "@tanstack/react-query";
import { Link, useNavigate, useSearchParams } from "react-router";
import { apiRequest } from "../../shared/api/apiClient";

export function ResetPasswordPage() {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const token = params.get("token") ?? "";
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [mismatch, setMismatch] = useState<string | null>(null);

  const mutation = useMutation({
    mutationFn: () =>
      apiRequest<void>("/api/v1/auth/reset-password", {
        method: "POST",
        body: { token, newPassword: password },
        skipAuth: true,
      }),
    onSuccess: () => navigate("/login", { replace: true }),
  });

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (password !== confirm) {
      setMismatch("Passwords do not match.");
      return;
    }
    setMismatch(null);
    mutation.mutate();
  };

  return (
    <main className="flex min-h-dvh items-center justify-center bg-[var(--pg-bg)] px-4 py-12">
      <div className="pg-surface pg-enter w-full max-w-[400px] space-y-5 rounded-2xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6">
        <div className="flex items-center gap-2.5">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
            <KeyRound className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-lg font-medium text-[var(--pg-text)]">Set a new password</h1>
            <p className="text-xs text-[var(--pg-text-secondary)]">All active sessions will be signed out</p>
          </div>
        </div>

        {!token ? (
          <div role="alert" className="rounded-lg border border-red-500/35 bg-red-500/10 p-3 text-sm text-[var(--pg-danger)]">
            Missing reset token. Request a new link on <Link to="/forgot-password" className="underline">Forgot password</Link>.
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-4">
            {mismatch || mutation.error ? (
              <div role="alert" className="flex items-start gap-2 rounded-lg border border-red-500/35 bg-red-500/10 px-3 py-2 text-sm text-[var(--pg-danger)]">
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.5} />
                <span>{mismatch ?? (mutation.error instanceof Error ? mutation.error.message : "Reset failed")}</span>
              </div>
            ) : null}
            <div className="space-y-1.5">
              <label htmlFor="reset-pass" className="block text-sm font-medium text-[var(--pg-text)]">New password</label>
              <input id="reset-pass" type="password" required minLength={8} maxLength={72} value={password} onChange={(e) => setPassword(e.target.value)} className="min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)]" />
            </div>
            <div className="space-y-1.5">
              <label htmlFor="reset-confirm" className="block text-sm font-medium text-[var(--pg-text)]">Confirm password</label>
              <input id="reset-confirm" type="password" required minLength={8} maxLength={72} value={confirm} onChange={(e) => setConfirm(e.target.value)} className="min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)]" />
            </div>
            <button type="submit" disabled={mutation.isPending} className="min-h-10 w-full rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50">
              {mutation.isPending ? "Updating..." : "Update password"}
            </button>
          </form>
        )}
      </div>
    </main>
  );
}
