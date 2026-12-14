import { useEffect, useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { AlertCircle, CheckCircle2, Users } from "lucide-react";
import { Link, useLocation, useNavigate, useParams } from "react-router";
import { refreshAccessTokenOnce } from "../../shared/api/apiClient";
import { useAuthStore } from "../../shared/store/authStore";
import { useWorkspaceStore } from "../../shared/store/workspaceStore";
import { useAcceptInvite } from "./useWorkspaces";

export function AcceptInvitePage() {
  const { token = "" } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const qc = useQueryClient();
  const accessToken = useAuthStore((s) => s.accessToken);
  const hasSession = useAuthStore((s) => s.hasSession);
  const setActiveWorkspaceId = useWorkspaceStore((s) => s.setActiveWorkspaceId);
  const acceptInvite = useAcceptInvite();
  const [checkedSession, setCheckedSession] = useState(Boolean(accessToken));

  useEffect(() => {
    if (accessToken || !hasSession) {
      setCheckedSession(true);
      return;
    }
    void refreshAccessTokenOnce().finally(() => setCheckedSession(true));
  }, [accessToken, hasSession]);

  const handleAccept = () => {
    acceptInvite.mutate(token, {
      onSuccess: (ws) => {
        setActiveWorkspaceId(ws.personal ? null : ws.id);
        void qc.invalidateQueries();
        navigate("/monitors", { replace: true });
      },
    });
  };

  return (
    <main className="flex min-h-dvh items-center justify-center bg-[var(--pg-bg)] px-4 py-12">
      <div className="pg-surface w-full max-w-[420px] space-y-4 rounded-2xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6">
        <div className="flex items-center gap-2.5">
          <Users className="h-5 w-5 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
          <h1 className="text-lg font-medium text-[var(--pg-text)]">Workspace Invitation</h1>
        </div>

        {!checkedSession ? (
          <p className="text-sm text-[var(--pg-text-secondary)]">Checking your session...</p>
        ) : !accessToken ? (
          <div className="space-y-3">
            <p className="text-sm text-[var(--pg-text-secondary)]">
              Sign in or create an account with the invited email address to join this workspace.
            </p>
            <div className="flex gap-2">
              <Link
                to="/login"
                state={{ from: location }}
                className="flex min-h-10 flex-1 items-center justify-center rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)]"
              >
                Sign in
              </Link>
              <Link
                to="/register"
                state={{ from: location }}
                className="flex min-h-10 flex-1 items-center justify-center rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-4 text-sm font-medium text-[var(--pg-text)]"
              >
                Register
              </Link>
            </div>
          </div>
        ) : acceptInvite.isSuccess ? (
          <div className="flex items-center gap-2 text-sm text-[var(--pg-ok)]">
            <CheckCircle2 className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
            <span>Joined workspace! Redirecting...</span>
          </div>
        ) : (
          <div className="space-y-4">
            <p className="text-sm text-[var(--pg-text-secondary)]">
              Accept this invite to collaborate on shared monitors, baselines, incidents, and alert channels.
            </p>
            {acceptInvite.error ? (
              <div role="alert" className="flex items-start gap-2 rounded-lg border border-red-500/35 bg-red-500/10 px-3 py-2 text-sm text-[var(--pg-danger)]">
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
                <span>{acceptInvite.error instanceof Error ? acceptInvite.error.message : "Failed to accept invite"}</span>
              </div>
            ) : null}
            <button
              type="button"
              disabled={!token || acceptInvite.isPending}
              onClick={handleAccept}
              className="min-h-10 w-full rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50"
            >
              {acceptInvite.isPending ? "Joining..." : "Accept Workspace Invite"}
            </button>
          </div>
        )}
      </div>
    </main>
  );
}
