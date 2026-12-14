import { useState, type FormEvent } from "react";
import { Check, Copy, Trash2, UserPlus, Users } from "lucide-react";
import { useAuthStore } from "../../shared/store/authStore";
import { useUiStore } from "../../shared/store/uiStore";
import {
  useActiveWorkspace,
  useInviteMember,
  useRemoveMember,
  useUpdateMemberRole,
  useWorkspaceMembers,
  type WorkspaceRole,
} from "./useWorkspaces";

export function WorkspaceTeamCard() {
  const user = useAuthStore((s) => s.user);
  const pushToast = useUiStore((s) => s.pushToast);
  const workspace = useActiveWorkspace();
  const wsId = workspace?.id ?? "";
  const isOwner = workspace?.role === "OWNER";

  const membersQuery = useWorkspaceMembers(wsId || null);
  const inviteMember = useInviteMember(wsId);
  const updateRole = useUpdateMemberRole(wsId);
  const removeMember = useRemoveMember(wsId);

  const [email, setEmail] = useState("");
  const [role, setRole] = useState<"EDITOR" | "VIEWER">("EDITOR");
  const [inviteLink, setInviteLink] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  if (!workspace) return null;

  const handleInvite = (e: FormEvent) => {
    e.preventDefault();
    inviteMember.mutate(
      { email: email.trim(), role },
      {
        onSuccess: (res) => {
          setEmail("");
          setInviteLink(`${window.location.origin}${res.invitePath}`);
          pushToast("success", `Invite created for ${res.invitedEmail}`);
        },
        onError: (err) => pushToast("error", err instanceof Error ? err.message : "Invite failed"),
      },
    );
  };

  const copyInvite = async () => {
    if (!inviteLink) return;
    await navigator.clipboard.writeText(inviteLink);
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  };

  const members = membersQuery.data ?? [];

  return (
    <section className="pg-surface space-y-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-accent)]">
            <Users className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          </div>
          <div>
            <h2 className="text-base font-medium text-[var(--pg-text)]">{workspace.name}</h2>
            <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
              Your role: <span className="font-medium text-[var(--pg-text)]">{workspace.role}</span> ·{" "}
              {workspace.personal ? "Switch to or create a team workspace in the sidebar to invite teammates." : `${members.length} member(s)`}
            </p>
          </div>
        </div>
      </div>

      {!workspace.personal && isOwner ? (
        <form onSubmit={handleInvite} className="space-y-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-bg)] p-3">
          <label className="block text-xs font-medium text-[var(--pg-text-secondary)]">Invite teammate by email</label>
          <div className="flex flex-col gap-2 sm:flex-row">
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="teammate@example.com"
              className="min-h-9 min-w-0 flex-1 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-3 text-sm text-[var(--pg-text)]"
            />
            <select
              aria-label="Invite role"
              value={role}
              onChange={(e) => setRole(e.target.value as "EDITOR" | "VIEWER")}
              className="min-h-9 rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-2.5 text-sm text-[var(--pg-text)]"
            >
              <option value="EDITOR">EDITOR</option>
              <option value="VIEWER">VIEWER</option>
            </select>
            <button
              type="submit"
              disabled={inviteMember.isPending}
              className="inline-flex min-h-9 items-center justify-center gap-1.5 rounded-lg bg-[var(--pg-accent)] px-3.5 text-sm font-medium text-[var(--pg-accent-ink)] disabled:opacity-50"
            >
              <UserPlus className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              <span>{inviteMember.isPending ? "Inviting..." : "Invite"}</span>
            </button>
          </div>
          {inviteLink ? (
            <div className="flex items-center justify-between gap-2 rounded-md border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2.5 py-1.5 font-mono text-xs text-[var(--pg-text-secondary)]">
              <span className="truncate">{inviteLink}</span>
              <button type="button" onClick={copyInvite} className="inline-flex shrink-0 items-center gap-1 text-[var(--pg-accent)] hover:underline">
                {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
                <span>{copied ? "Copied" : "Copy link"}</span>
              </button>
            </div>
          ) : null}
        </form>
      ) : null}

      <ul className="divide-y divide-[var(--pg-hairline)] rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-bg)]">
        {members.map((m) => {
          const isSelf = user?.id === m.userId;
          return (
            <li key={m.userId} className="flex flex-wrap items-center justify-between gap-3 px-3.5 py-2.5">
              <div className="min-w-0">
                <p className="truncate text-sm font-medium text-[var(--pg-text)]">
                  {m.displayName} {isSelf ? "(You)" : ""}
                </p>
                <p className="truncate text-xs text-[var(--pg-text-muted)]">{m.email}</p>
              </div>
              <div className="flex items-center gap-2">
                {isOwner && !isSelf ? (
                  <>
                    <select
                      aria-label={`Role for ${m.displayName}`}
                      value={m.role}
                      onChange={(e) => updateRole.mutate({ userId: m.userId, role: e.target.value as WorkspaceRole })}
                      className="min-h-8 rounded-md border border-[var(--pg-border-strong)] bg-[var(--pg-card)] px-2 text-xs text-[var(--pg-text)]"
                    >
                      <option value="OWNER">OWNER</option>
                      <option value="EDITOR">EDITOR</option>
                      <option value="VIEWER">VIEWER</option>
                    </select>
                    <button
                      type="button"
                      aria-label={`Remove ${m.displayName}`}
                      onClick={() => removeMember.mutate(m.userId)}
                      className="rounded p-1.5 text-[var(--pg-text-muted)] hover:text-[var(--pg-danger)]"
                    >
                      <Trash2 className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
                    </button>
                  </>
                ) : (
                  <span className="rounded border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5 text-xs font-medium text-[var(--pg-text-secondary)]">
                    {m.role}
                  </span>
                )}
              </div>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
