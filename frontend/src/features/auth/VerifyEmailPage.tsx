import { useEffect, useState } from "react";
import { AlertCircle, CheckCircle2, MailCheck } from "lucide-react";
import { Link, useSearchParams } from "react-router";
import { apiRequest } from "../../shared/api/apiClient";

export function VerifyEmailPage() {
  const [params] = useSearchParams();
  const token = params.get("token") ?? "";
  const [status, setStatus] = useState<"idle" | "loading" | "success" | "error">(token ? "loading" : "error");
  const [errorMsg, setErrorMsg] = useState(token ? "" : "Missing verification token in URL.");

  useEffect(() => {
    if (!token) return;
    let active = true;
    apiRequest<void>("/api/v1/auth/verify-email", { method: "POST", body: { token }, skipAuth: true })
      .then(() => { if (active) setStatus("success"); })
      .catch((err) => {
        if (active) {
          setStatus("error");
          setErrorMsg(err instanceof Error ? err.message : "Verification link is invalid or expired.");
        }
      });
    return () => { active = false; };
  }, [token]);

  return (
    <main className="flex min-h-dvh items-center justify-center bg-[var(--pg-bg)] px-4 py-12">
      <div className="pg-surface pg-enter w-full max-w-[420px] space-y-4 rounded-2xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6 text-center">
        <div className="mx-auto flex h-10 w-10 items-center justify-center rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
          {status === "success" ? <CheckCircle2 className="h-5 w-5 text-[var(--pg-ok)]" strokeWidth={1.5} /> :
            status === "error" ? <AlertCircle className="h-5 w-5 text-[var(--pg-danger)]" strokeWidth={1.5} /> :
            <MailCheck className="h-5 w-5" strokeWidth={1.5} />}
        </div>
        <h1 className="text-lg font-medium text-[var(--pg-text)]">
          {status === "loading" ? "Verifying your email..." : status === "success" ? "Email verified" : "Verification failed"}
        </h1>
        <p className="text-sm text-[var(--pg-text-secondary)]">
          {status === "loading"
            ? "Confirming your verification token."
            : status === "success"
              ? "Your email address is now verified on SilentCore."
              : errorMsg}
        </p>
        <div className="pt-2">
          <Link to="/monitors" className="inline-flex min-h-10 items-center justify-center rounded-lg bg-[var(--pg-accent)] px-5 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90">
            Continue to SilentCore
          </Link>
        </div>
      </div>
    </main>
  );
}
