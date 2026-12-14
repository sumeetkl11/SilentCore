import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, Laptop, LogOut, ShieldAlert, Trash2 } from "lucide-react";
import { useNavigate } from "react-router";
import { apiRequest } from "../../shared/api/apiClient";
import type { ActiveSessionDto } from "../../shared/api/types";
import { useAuthStore } from "../../shared/store/authStore";
import { useUiStore } from "../../shared/store/uiStore";
import { ConfirmDialog } from "../../shared/ui/ConfirmDialog";

const SESSIONS_QUERY_KEY = ["auth", "sessions"] as const;

const fmtDate = (iso: string | null) =>
  iso ? new Date(iso).toLocaleString(undefined, { month: "short", day: "numeric", hour: "2-digit", minute: "2-digit" }) : "—";

export function ActiveSessionsCard() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const clearSession = useAuthStore((s) => s.clearSession);
  const pushToast = useUiStore((s) => s.pushToast);

  const [confirmRevokeAll, setConfirmRevokeAll] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [currentPassword, setCurrentPassword] = useState("");
  const [confirmEmail, setConfirmEmail] = useState("");
  const needsPassword = user?.hasPassword !== false;

  const sessionsQuery = useQuery({
    queryKey: SESSIONS_QUERY_KEY,
    queryFn: () => apiRequest<ActiveSessionDto[]>("/api/v1/auth/sessions"),
  });

  const revokeOne = useMutation({
    mutationFn: (session: ActiveSessionDto) =>
      apiRequest<void>(`/api/v1/auth/sessions/${session.id}`, { method: "DELETE" }).then(() => session.current),
    onSuccess: (wasCurrent) => {
      if (wasCurrent) {
        clearSession();
        queryClient.clear();
        navigate("/login", { replace: true });
        return;
      }
      void queryClient.invalidateQueries({ queryKey: SESSIONS_QUERY_KEY });
      pushToast("info", "Session revoked");
    },
    onError: (err) => pushToast("error", err instanceof Error ? err.message : "Failed to revoke session"),
  });

  const revokeAll = useMutation({
    mutationFn: () => apiRequest<void>("/api/v1/auth/sessions/revoke-all", { method: "POST" }),
    onSuccess: () => {
      setConfirmRevokeAll(false);
      clearSession();
      queryClient.clear();
      navigate("/login", { replace: true });
    },
    onError: (err) => pushToast("error", err instanceof Error ? err.message : "Failed to revoke sessions"),
  });

  const deleteAccount = useMutation({
    mutationFn: () =>
      apiRequest<void>("/api/v1/auth/account/delete", {
        method: "POST",
        body: needsPassword ? { currentPassword } : { confirmEmail },
      }),
    onSuccess: () => {
      setConfirmDelete(false);
      clearSession();
      queryClient.clear();
      navigate("/", { replace: true });
    },
  });

  const deleteInputValue = needsPassword ? currentPassword : confirmEmail;
  const handleDeleteSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!deleteInputValue.trim()) return;
    setConfirmDelete(true);
  };

  const sessions = sessionsQuery.data ?? [];

  return (
    <div className="space-y-5">
      <section className="pg-surface space-y-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="flex items-start gap-3">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
              <Laptop className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
            </div>
            <div>
              <h2 className="text-base font-medium text-[var(--pg-text)]">Active sessions</h2>
              <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
                Refresh cookies are stored as HttpOnly first-party cookies. Revoke individual devices or sign out everywhere.
              </p>
            </div>
          </div>

          <button
            type="button"
            disabled={sessions.length === 0 || revokeAll.isPending}
            onClick={() => setConfirmRevokeAll(true)}
            className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-3 text-xs font-medium text-[var(--pg-text)] hover:border-red-500/40 hover:text-[var(--pg-danger)] disabled:opacity-50"
          >
            <LogOut className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
            <span>Revoke all devices</span>
          </button>
        </div>

        {sessionsQuery.isError ? (
          <div role="alert" className="flex items-center justify-between gap-3 rounded-lg border border-red-500/35 bg-red-500/10 px-3.5 py-2.5 text-sm text-[var(--pg-danger)]">
            <span>{sessionsQuery.error instanceof Error ? sessionsQuery.error.message : "Unable to load active sessions"}</span>
            <button type="button" onClick={() => void sessionsQuery.refetch()} className="text-xs font-medium underline">Retry</button>
          </div>
        ) : sessionsQuery.isLoading ? (
          <p className="text-sm text-[var(--pg-text-muted)]">Loading sessions...</p>
        ) : sessions.length === 0 ? (
          <p className="text-sm text-[var(--pg-text-muted)]">No active sessions found.</p>
        ) : (
          <ul className="divide-y divide-[var(--pg-hairline)] rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-bg)]">
            {sessions.map((s) => (
              <li key={s.id} className="flex flex-wrap items-center justify-between gap-3 px-3.5 py-3">
                <div className="min-w-0 space-y-0.5">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="truncate text-sm font-medium text-[var(--pg-text)]">
                      {s.userAgent || "Unknown client"}
                    </span>
                    {s.current ? (
                      <span className="rounded border border-emerald-500/35 bg-emerald-500/10 px-2 py-0.5 text-[11px] font-medium text-[var(--pg-ok)]">
                        Current
                      </span>
                    ) : null}
                  </div>
                  <p className="text-xs text-[var(--pg-text-muted)]">
                    IP: {s.ipSummary ?? "—"} · Last active: {fmtDate(s.lastUsedAt ?? s.createdAt)} · Expires: {fmtDate(s.expiresAt)}
                  </p>
                </div>
                <button
                  type="button"
                  disabled={revokeOne.isPending}
                  onClick={() => revokeOne.mutate(s)}
                  className="inline-flex min-h-8 items-center gap-1 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-2.5 text-xs font-medium text-[var(--pg-text-secondary)] hover:border-red-500/40 hover:text-[var(--pg-danger)] disabled:opacity-50"
                >
                  <Trash2 className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
                  <span>Revoke</span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="pg-surface space-y-3 rounded-xl border border-red-500/30 bg-[var(--pg-card)] p-5">
        <div className="flex items-start gap-3">
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-red-500/35 bg-red-500/10 text-[var(--pg-danger)]">
            <ShieldAlert className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          </div>
          <div>
            <h2 className="text-base font-medium text-[var(--pg-text)]">Delete account</h2>
            <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
              {needsPassword
                ? "Permanently deletes your account, monitors, incidents, and encrypted secrets. Enter your current password to confirm."
                : "Permanently deletes your account, monitors, incidents, and encrypted secrets. Type your account email to confirm."}
            </p>
          </div>
        </div>

        {deleteAccount.error ? (
          <div role="alert" className="flex items-center gap-2 rounded-lg border border-red-500/35 bg-red-500/10 px-3 py-2 text-sm text-[var(--pg-danger)]">
            <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            <span>{deleteAccount.error instanceof Error ? deleteAccount.error.message : "Failed to delete account"}</span>
          </div>
        ) : null}

        <form onSubmit={handleDeleteSubmit} className="flex flex-col gap-2 sm:flex-row">
          <input
            type={needsPassword ? "password" : "email"}
            required
            aria-label={needsPassword ? "Current password to delete account" : "Account email to confirm deletion"}
            value={deleteInputValue}
            onChange={(e) => (needsPassword ? setCurrentPassword(e.target.value) : setConfirmEmail(e.target.value))}
            placeholder={needsPassword ? "Current password" : (user?.email ?? "Your account email")}
            className="min-h-10 min-w-0 flex-1 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-bg)] px-3 text-sm text-[var(--pg-text)]"
          />
          <button
            type="submit"
            disabled={!deleteInputValue.trim() || deleteAccount.isPending}
            className="min-h-10 rounded-lg bg-[var(--pg-danger)] px-4 text-sm font-medium text-white hover:opacity-90 disabled:opacity-50"
          >
            Delete account
          </button>
        </form>
      </section>

      <ConfirmDialog
        open={confirmRevokeAll}
        title="Sign out from all devices?"
        description="This revokes every active refresh session, including this browser."
        confirmLabel="Revoke all sessions"
        destructive
        busy={revokeAll.isPending}
        onCancel={() => setConfirmRevokeAll(false)}
        onConfirm={() => revokeAll.mutate()}
      />

      <ConfirmDialog
        open={confirmDelete}
        title="Permanently delete your account?"
        description="All monitors, check history, baselines, incidents, and alert channels will be removed immediately."
        confirmLabel="Delete my account"
        destructive
        busy={deleteAccount.isPending}
        onCancel={() => setConfirmDelete(false)}
        onConfirm={() => deleteAccount.mutate()}
      />
    </div>
  );
}
