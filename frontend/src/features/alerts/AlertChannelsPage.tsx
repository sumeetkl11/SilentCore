import { useState, type FormEvent } from "react";
import { AlertCircle, Mail, Plus, Send, Trash2, Webhook } from "lucide-react";
import { ApiError } from "../../shared/api/apiClient";
import type { AlertChannelDto, AlertChannelType } from "../../shared/api/types";
import { ConfirmDialog } from "../../shared/ui/ConfirmDialog";
import { EmptyState } from "../../shared/ui/EmptyState";
import {
  useAlertChannels,
  useCreateAlertChannel,
  useDeleteAlertChannel,
  useTestAlertChannel,
} from "./useAlertChannels";

function validateDestination(type: AlertChannelType, value: string): string | null {
  const trimmed = value.trim();
  if (!trimmed) return "Destination is required.";
  if (type === "RESEND_EMAIL") {
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed) ? null : "Enter a valid email address.";
  }
  try {
    const parsed = new URL(trimmed);
    return parsed.protocol === "https:" || parsed.protocol === "http:"
      ? null
      : "Webhook URL must start with http:// or https://.";
  } catch {
    return "Enter a valid webhook URL.";
  }
}

const inputClass =
  "min-h-9 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm text-[var(--pg-text)] placeholder:text-[var(--pg-text-muted)]";

export function AlertChannelsPage() {
  const [channelType, setChannelType] = useState<AlertChannelType>("RESEND_EMAIL");
  const [destination, setDestination] = useState("");
  const [cooldownMinutes, setCooldownMinutes] = useState(15);
  const [touched, setTouched] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState<AlertChannelDto | null>(null);
  const [testingId, setTestingId] = useState<string | null>(null);

  const { data: channels = [], isLoading, isError, error, refetch } = useAlertChannels();
  const createChannel = useCreateAlertChannel();
  const testChannel = useTestAlertChannel();
  const deleteChannel = useDeleteAlertChannel();

  const apiFieldError =
    createChannel.error instanceof ApiError ? createChannel.error.fieldErrors?.destination : undefined;
  const destinationError = touched ? (validateDestination(channelType, destination) ?? apiFieldError) : apiFieldError;

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (validateDestination(channelType, destination)) return;
    createChannel.mutate(
      {
        channelType,
        destination: destination.trim(),
        cooldownMinutes: Math.max(1, Number(cooldownMinutes) || 15),
      },
      {
        onSuccess: () => {
          setDestination("");
          setCooldownMinutes(15);
          setTouched(false);
        },
      },
    );
  };

  return (
    <div className="pg-enter space-y-6">
      <div>
        <h1 className="text-xl font-medium tracking-tight text-[var(--pg-text)]">Alert channels</h1>
        <p className="mt-1 text-sm text-[var(--pg-text-secondary)]">
          Configure personal Resend email addresses and webhook endpoints with deduplication cooldowns.
        </p>
      </div>

      <form
        onSubmit={handleSubmit}
        noValidate
        className="pg-surface grid grid-cols-1 gap-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5 md:grid-cols-[180px_1fr_140px_auto] md:items-end"
      >
        <label className="flex flex-col gap-1.5 text-xs font-medium text-[var(--pg-text-secondary)]">
          <span>Channel type</span>
          <select
            value={channelType}
            onChange={(e) => {
              setChannelType(e.target.value as AlertChannelType);
              setTouched(false);
            }}
            className={inputClass}
          >
            <option value="RESEND_EMAIL">Resend email</option>
            <option value="WEBHOOK">Webhook</option>
          </select>
        </label>

        <label className="flex flex-col gap-1.5 text-xs font-medium text-[var(--pg-text-secondary)]">
          <span>{channelType === "RESEND_EMAIL" ? "Email address" : "Webhook URL"}</span>
          <input
            type={channelType === "RESEND_EMAIL" ? "email" : "url"}
            value={destination}
            onBlur={() => setTouched(true)}
            onChange={(e) => setDestination(e.target.value)}
            aria-invalid={Boolean(destinationError)}
            placeholder={channelType === "RESEND_EMAIL" ? "oncall@example.com" : "https://hooks.example.com/silentcore"}
            className={inputClass}
          />
          {destinationError ? <span className="text-xs text-[var(--pg-danger)]">{destinationError}</span> : null}
        </label>

        <label className="flex flex-col gap-1.5 text-xs font-medium text-[var(--pg-text-secondary)]">
          <span>Cooldown (min)</span>
          <input
            type="number"
            min={1}
            max={1440}
            value={cooldownMinutes}
            onChange={(e) => setCooldownMinutes(Number(e.target.value))}
            className={`tabular-nums ${inputClass}`}
          />
        </label>

        <button
          type="submit"
          disabled={createChannel.isPending}
          className="inline-flex min-h-9 items-center justify-center gap-2 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50"
        >
          <Plus className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          <span>{createChannel.isPending ? "Adding..." : "Add channel"}</span>
        </button>
      </form>

      {isLoading ? (
        <div className="rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-6 text-sm text-[var(--pg-text-secondary)]">
          Loading alert channels...
        </div>
      ) : isError ? (
        <div role="alert" className="flex items-center justify-between gap-4 rounded-xl border border-red-500/35 bg-red-500/10 p-4 text-sm text-[var(--pg-danger)]">
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            {error instanceof Error ? error.message : "Failed to load alert channels."}
          </span>
          <button type="button" onClick={() => void refetch()} className="min-h-8 rounded-lg border border-red-500/40 px-3 text-xs font-medium">
            Retry
          </button>
        </div>
      ) : channels.length === 0 ? (
        <EmptyState
          title="No alert channels configured"
          description="Add a Resend email address or webhook URL above to receive downtime and schema drift notifications."
        />
      ) : (
        <ul className="space-y-3">
          {channels.map((channel) => {
            const Icon = channel.channelType === "RESEND_EMAIL" ? Mail : Webhook;
            const isTesting = testingId === channel.id && testChannel.isPending;
            return (
              <li
                key={channel.id}
                className="pg-surface flex flex-wrap items-center justify-between gap-4 rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-4"
              >
                <div className="flex items-center gap-3">
                  <div className="flex h-9 w-9 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-secondary)]">
                    <Icon className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                  </div>
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-sm text-[var(--pg-text)]">{channel.destination}</span>
                      <span
                        className={`rounded-md border px-2 py-0.5 text-xs font-medium ${
                          channel.enabled
                            ? "border-emerald-500/30 bg-emerald-500/10 text-[var(--pg-ok)]"
                            : "border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-[var(--pg-text-muted)]"
                        }`}
                      >
                        {channel.enabled ? "Active" : "Disabled"}
                      </span>
                    </div>
                    <p className="tabular-nums mt-0.5 text-xs text-[var(--pg-text-secondary)]">
                      {channel.channelType === "RESEND_EMAIL" ? "Resend email" : "Webhook"} · {channel.cooldownMinutes}m cooldown
                    </p>
                  </div>
                </div>

                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    disabled={isTesting}
                    onClick={() => {
                      setTestingId(channel.id);
                      testChannel.mutate(channel.id, { onSettled: () => setTestingId(null) });
                    }}
                    className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm font-medium text-[var(--pg-text)] hover:border-[var(--pg-border-strong)] disabled:opacity-50"
                  >
                    <Send className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                    <span>{isTesting ? "Sending..." : "Send Test"}</span>
                  </button>
                  <button
                    type="button"
                    aria-label={`Delete ${channel.destination}`}
                    onClick={() => setDeleteTarget(channel)}
                    className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm font-medium text-[var(--pg-danger)] hover:border-red-500/40"
                  >
                    <Trash2 className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                    <span>Delete</span>
                  </button>
                </div>
              </li>
            );
          })}
        </ul>
      )}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete alert channel?"
        description={deleteTarget ? `Notifications will stop delivering to ${deleteTarget.destination}.` : ""}
        confirmLabel="Delete channel"
        destructive
        busy={deleteChannel.isPending}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={() => {
          if (!deleteTarget) return;
          deleteChannel.mutate(deleteTarget.id, { onSuccess: () => setDeleteTarget(null) });
        }}
      />
    </div>
  );
}
