import { BarChart3, KeyRound, Laptop, MailCheck, User, Users } from "lucide-react";
import { useMutation } from "@tanstack/react-query";
import { useSearchParams } from "react-router";
import { apiRequest } from "../../shared/api/apiClient";
import { useAuthStore } from "../../shared/store/authStore";
import { useUiStore } from "../../shared/store/uiStore";
import { AiObservabilityPage } from "../ai-usage/AiObservabilityPage";
import { WorkspaceActivityFeed } from "../workspaces/WorkspaceActivityFeed";
import { WorkspaceDeployAndStatusCard } from "../workspaces/WorkspaceDeployAndStatusCard";
import { WorkspaceTeamCard } from "../workspaces/WorkspaceTeamCard";
import { ActiveSessionsCard } from "./ActiveSessionsCard";
import { ByokKeyCard } from "./ByokKeyCard";
import { RecoveryCodeCard } from "./RecoveryCodeCard";

type SettingsTab = "ai-key" | "team" | "sessions" | "ai-usage";

const TABS: ReadonlyArray<{ id: SettingsTab; label: string; Icon: typeof KeyRound }> = [
  { id: "ai-key", label: "AI & BYOK Key", Icon: KeyRound },
  { id: "team", label: "Team & Activity", Icon: Users },
  { id: "sessions", label: "Sessions & Account", Icon: Laptop },
  { id: "ai-usage", label: "AI Activity & Stats", Icon: BarChart3 },
];

export function SettingsPage() {
  const user = useAuthStore((s) => s.user);
  const pushToast = useUiStore((s) => s.pushToast);
  const [searchParams, setSearchParams] = useSearchParams();
  const resendVerify = useMutation({
    mutationFn: () => apiRequest<void>("/api/v1/auth/verify-email/resend", { method: "POST" }),
    onSuccess: () => pushToast("info", "Verification email sent if delivery is enabled"),
    onError: (err) => pushToast("error", err instanceof Error ? err.message : "Failed to send verification email"),
  });
  const tabParam = searchParams.get("tab");
  const activeTab: SettingsTab =
    tabParam === "ai-usage" ? "ai-usage" : tabParam === "sessions" ? "sessions" : tabParam === "team" ? "team" : "ai-key";

  const selectTab = (tab: SettingsTab) => {
    setSearchParams(tab === "ai-key" ? {} : { tab }, { replace: true });
  };

  return (
    <div className="pg-enter space-y-6">
      <div>
        <h1 className="text-xl font-medium tracking-tight text-[var(--pg-text)]">Settings</h1>
        <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
          Manage your optional Bring-Your-Own Gemini API key, active browser sessions, and estimated SilentCore AI activity.
        </p>
      </div>

      <div
        role="tablist"
        aria-label="Settings sections"
        className="flex flex-wrap gap-2 border-b border-[var(--pg-hairline)] pb-3"
      >
        {TABS.map(({ id, label, Icon }) => {
          const selected = activeTab === id;
          return (
            <button
              key={id}
              type="button"
              role="tab"
              aria-selected={selected}
              onClick={() => selectTab(id)}
              className={`inline-flex min-h-9 items-center gap-2 rounded-lg border px-3.5 text-sm font-medium transition-colors ${
                selected
                  ? "border-[var(--pg-accent)] bg-[var(--pg-raised)] text-[var(--pg-text)]"
                  : "border-[var(--pg-hairline)] bg-transparent text-[var(--pg-text-secondary)] hover:bg-[var(--pg-raised)]/60 hover:text-[var(--pg-text)]"
              }`}
            >
              <Icon className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              <span>{label}</span>
            </button>
          );
        })}
      </div>

      {activeTab === "ai-key" ? (
        <div className="space-y-5">
          {user ? (
            <section className="pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-secondary)]">
                    <User className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                  </div>
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="truncate text-sm font-medium text-[var(--pg-text)]">{user.displayName}</h2>
                      <span className={`rounded border px-2 py-0.5 text-[11px] font-medium ${user.emailVerified ? "border-emerald-500/35 bg-emerald-500/10 text-[var(--pg-ok)]" : "border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-muted)]"}`}>
                        {user.emailVerified ? "Verified" : "Unverified"}
                      </span>
                    </div>
                    <p className="truncate text-xs text-[var(--pg-text-muted)]">
                      {user.email} · Monitor quota: {user.monitorQuota}
                    </p>
                  </div>
                </div>
                {!user.emailVerified ? (
                  <button
                    type="button"
                    disabled={resendVerify.isPending}
                    onClick={() => resendVerify.mutate()}
                    className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-3 text-xs font-medium text-[var(--pg-text)] hover:border-[var(--pg-accent)] disabled:opacity-50"
                  >
                    <MailCheck className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
                    <span>{resendVerify.isPending ? "Sending..." : "Verify email"}</span>
                  </button>
                ) : null}
              </div>
            </section>
          ) : null}

          <ByokKeyCard />
        </div>
      ) : activeTab === "team" ? (
        <div className="space-y-5">
          <WorkspaceTeamCard />
          <WorkspaceDeployAndStatusCard />
          <WorkspaceActivityFeed />
        </div>
      ) : activeTab === "sessions" ? (
        <div className="space-y-5">
          <RecoveryCodeCard />
          <ActiveSessionsCard />
        </div>
      ) : (
        <AiObservabilityPage embedded />
      )}
    </div>
  );
}
