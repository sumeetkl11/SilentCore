import { useState, type FormEvent } from "react";
import { Activity, AlertCircle, CheckCircle2 } from "lucide-react";
import { useMutation } from "@tanstack/react-query";
import { Link, useNavigate } from "react-router";
import { apiRequest } from "../../shared/api/apiClient";

export function ForgotPasswordPage() {
  const navigate = useNavigate();
  const [mode, setMode] = useState<"email" | "recovery">("email");
  const [email, setEmail] = useState("");
  const [recoveryCode, setRecoveryCode] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [emailSent, setEmailSent] = useState(false);

  const forgotMutation = useMutation({
    mutationFn: () =>
      apiRequest<void>("/api/v1/auth/forgot-password", {
        method: "POST",
        body: { email: email.trim() },
        skipAuth: true,
      }),
    onSuccess: () => setEmailSent(true),
  });

  const recoveryMutation = useMutation({
    mutationFn: () =>
      apiRequest<void>("/api/v1/auth/recovery-code/reset", {
        method: "POST",
        body: { email: email.trim(), recoveryCode: recoveryCode.trim(), newPassword },
        skipAuth: true,
      }),
    onSuccess: () => navigate("/login", { replace: true }),
  });

  const activeError = mode === "email" ? forgotMutation.error : recoveryMutation.error;
  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (mode === "email") forgotMutation.mutate();
    else recoveryMutation.mutate();
  };

  return (
    <main className="flex min-h-dvh items-center justify-center bg-[var(--pg-bg)] px-4 py-12">
      <div className="pg-surface pg-enter w-full max-w-[420px] space-y-5 rounded-2xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6">
        <div className="flex items-center gap-2.5">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
            <Activity className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-lg font-medium text-[var(--pg-text)]">Recover your account</h1>
            <p className="text-xs text-[var(--pg-text-secondary)]">Reset via email link or one-time recovery code</p>
          </div>
        </div>

        <div className="flex gap-2" role="group" aria-label="Recovery method">
          <button type="button" onClick={() => { setMode("email"); setEmailSent(false); }} className={`min-h-9 flex-1 rounded-lg border px-3 text-xs font-medium ${mode === "email" ? "border-[var(--pg-accent)] bg-[var(--pg-accent)] text-[var(--pg-accent-ink)]" : "border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-secondary)]"}`}>
            Email link
          </button>
          <button type="button" onClick={() => setMode("recovery")} className={`min-h-9 flex-1 rounded-lg border px-3 text-xs font-medium ${mode === "recovery" ? "border-[var(--pg-accent)] bg-[var(--pg-accent)] text-[var(--pg-accent-ink)]" : "border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-secondary)]"}`}>
            Recovery code
          </button>
        </div>

        {activeError ? (
          <div role="alert" className="flex items-start gap-2 rounded-lg border border-red-500/35 bg-red-500/10 px-3 py-2.5 text-sm text-[var(--pg-danger)]">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.5} />
            <span>{activeError instanceof Error ? activeError.message : "Request failed"}</span>
          </div>
        ) : null}

        {mode === "email" && emailSent ? (
          <div className="space-y-3 rounded-lg border border-emerald-500/35 bg-emerald-500/10 p-3.5 text-sm text-[var(--pg-text)]">
            <div className="flex items-center gap-2 font-medium text-[var(--pg-ok)]">
              <CheckCircle2 className="h-4 w-4" strokeWidth={1.5} />
              <span>Check your inbox</span>
            </div>
            <p className="text-xs text-[var(--pg-text-secondary)]">
              If an account exists for that email, a password reset link valid for 30 minutes has been sent.
            </p>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="space-y-1.5">
              <label htmlFor="rec-email" className="block text-sm font-medium text-[var(--pg-text)]">Email</label>
              <input id="rec-email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} className="min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)]" placeholder="you@example.com" />
            </div>
            {mode === "recovery" ? (
              <>
                <div className="space-y-1.5">
                  <label htmlFor="rec-code" className="block text-sm font-medium text-[var(--pg-text)]">Recovery code</label>
                  <input id="rec-code" type="text" required value={recoveryCode} onChange={(e) => setRecoveryCode(e.target.value)} className="min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 font-mono text-sm text-[var(--pg-text)]" placeholder="PG-XXXX-XXXX-XXXX-XXXX" />
                </div>
                <div className="space-y-1.5">
                  <label htmlFor="rec-pass" className="block text-sm font-medium text-[var(--pg-text)]">New password</label>
                  <input id="rec-pass" type="password" required minLength={8} maxLength={72} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} className="min-h-10 w-full rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)]" />
                </div>
              </>
            ) : null}
            <button type="submit" disabled={forgotMutation.isPending || recoveryMutation.isPending} className="min-h-10 w-full rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50">
              {mode === "email" ? (forgotMutation.isPending ? "Sending..." : "Send reset link") : (recoveryMutation.isPending ? "Resetting..." : "Reset password")}
            </button>
          </form>
        )}

        <p className="text-center text-sm text-[var(--pg-text-secondary)]">
          Remembered your password? <Link to="/login" className="font-medium text-[var(--pg-accent)] hover:underline">Back to sign in</Link>
        </p>
      </div>
    </main>
  );
}
