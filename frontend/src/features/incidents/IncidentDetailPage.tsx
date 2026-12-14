import { useState, type FormEvent } from "react";
import { AlertCircle, ArrowLeft, CheckCircle2, Cpu, ShieldCheck } from "lucide-react";
import { Link, useParams } from "react-router";
import { JsonSchemaDiffView } from "../../shared/ui/JsonSchemaDiffView";
import { SeverityBadge } from "../../shared/ui/SeverityBadge";
import { PostMortemCard } from "./PostMortemCard";
import {
  isAiDisabledError,
  useAcceptBaseline,
  useExplainIncident,
  useIncidentDetail,
  useResolveIncident,
} from "./useIncidents";

const formatDate = (iso: string | null) => (iso ? new Date(iso).toLocaleString() : "—");
const cardClass = "pg-surface rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5";
const pillClass = "rounded-md border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-2 py-0.5 font-mono text-xs";

export function IncidentDetailPage() {
  const { id = "" } = useParams<{ id: string }>();
  const [resolutionNote, setResolutionNote] = useState("");
  const { data: incident, isLoading, isError, error, refetch } = useIncidentDetail(id);
  const acceptBaseline = useAcceptBaseline();
  const resolveIncident = useResolveIncident(id);
  const explainIncident = useExplainIncident(id);

  if (isLoading) return <div className={`${cardClass} text-sm text-[var(--pg-text-secondary)]`}>Loading incident details...</div>;

  if (isError || !incident) {
    return (
      <div className="space-y-4">
        <Link to="/incidents" className="inline-flex items-center gap-1.5 text-sm text-[var(--pg-text-secondary)] hover:text-[var(--pg-text)]">
          <ArrowLeft className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          <span>Back to incidents</span>
        </Link>
        <div role="alert" className="flex items-center justify-between gap-4 rounded-xl border border-red-500/35 bg-red-500/10 p-4 text-sm text-[var(--pg-danger)]">
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
            {error instanceof Error ? error.message : "Incident not found."}
          </span>
          <button type="button" onClick={() => void refetch()} className="min-h-8 rounded-lg border border-red-500/40 px-3 text-xs font-medium">
            Retry
          </button>
        </div>
      </div>
    );
  }

  const aiDisabled = isAiDisabledError(explainIncident.error);
  const changes = incident.structuralDiff?.changes ?? [];
  const handleResolve = (e: FormEvent) => {
    e.preventDefault();
    resolveIncident.mutate(resolutionNote);
  };

  return (
    <div className="pg-enter space-y-6">
      <div className="space-y-2">
        <Link to="/incidents" className="inline-flex items-center gap-1.5 text-xs font-medium text-[var(--pg-text-secondary)] hover:text-[var(--pg-text)]">
          <ArrowLeft className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          <span>All incidents</span>
        </Link>
        <h1 className="text-xl font-medium tracking-tight text-[var(--pg-text)]">{incident.summary}</h1>
        <div className="flex flex-wrap items-center gap-2 text-xs text-[var(--pg-text-secondary)]">
          <SeverityBadge severity={incident.severity} />
          <span className={pillClass}>{incident.status}</span>
          <span className={pillClass}>{incident.kind}</span>
          <Link to={`/monitors/${incident.monitorId}`} className="text-[var(--pg-accent)] hover:underline">
            {incident.monitorName ?? incident.monitorId}
          </Link>
          <span className="tabular-nums">Opened {formatDate(incident.openedAt)}</span>
          {incident.resolvedAt ? <span className="tabular-nums">Resolved {formatDate(incident.resolvedAt)}</span> : null}
        </div>
      </div>

      {(incident.kind === "SCHEMA_DRIFT" || incident.structuralDiff) && (
        <section className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="text-base font-medium text-[var(--pg-text)]">Structural schema diff</h2>
              {incident.structuralDiff?.diffFingerprint ? (
                <p className="font-mono text-xs text-[var(--pg-text-muted)]">Fingerprint: {incident.structuralDiff.diffFingerprint}</p>
              ) : null}
            </div>
            <button
              type="button"
              disabled={acceptBaseline.isPending}
              onClick={() => acceptBaseline.mutate({ monitorId: incident.monitorId, incidentId: incident.id })}
              className="inline-flex min-h-9 items-center gap-2 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50"
            >
              <ShieldCheck className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              <span>{acceptBaseline.isPending ? "Promoting..." : "Accept New Baseline"}</span>
            </button>
          </div>
          <JsonSchemaDiffView changes={changes} />
        </section>
      )}

      <section className={`${cardClass} space-y-4`}>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <Cpu className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
            <h2 className="text-base font-medium text-[var(--pg-text)]">AI drift explanation</h2>
          </div>
          <button
            type="button"
            disabled={explainIncident.isPending}
            onClick={() => explainIncident.mutate()}
            className="min-h-9 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 text-sm font-medium text-[var(--pg-text)] hover:border-[var(--pg-border-strong)] disabled:opacity-50"
          >
            {explainIncident.isPending ? "Analyzing..." : incident.aiExplanation ? "Re-run explanation" : "Generate explanation"}
          </button>
        </div>

        {aiDisabled ? (
          <p className="rounded-lg border border-[var(--pg-border-strong)] bg-[var(--pg-raised)] px-4 py-3 text-sm text-[var(--pg-text-secondary)]">
            AI drift explanations are disabled (<code>AI_DISABLED</code>). Deterministic schema diffing and incident alerting remain active.
          </p>
        ) : incident.aiExplanation ? (
          <div className="space-y-3 text-sm">
            <p className="text-[var(--pg-text)]">{incident.aiExplanation.summary}</p>
            <p className="text-[var(--pg-text-secondary)]">
              <strong className="font-medium text-[var(--pg-text)]">Probable impact: </strong>
              {incident.aiExplanation.probableImpact}
            </p>
            {incident.aiExplanation.recommendedChecks.length > 0 && (
              <ul className="list-disc space-y-1 pl-5 text-[var(--pg-text-secondary)]">
                {incident.aiExplanation.recommendedChecks.map((check) => <li key={check}>{check}</li>)}
              </ul>
            )}
            {incident.aiExplanation.evidenceCitations.length > 0 && (
              <div className="flex flex-wrap gap-2">
                {incident.aiExplanation.evidenceCitations.map((cite) => (
                  <span key={cite} className={`${pillClass} text-[var(--pg-text-secondary)]`}>{cite}</span>
                ))}
              </div>
            )}
          </div>
        ) : (
          <p className="text-sm text-[var(--pg-text-secondary)]">
            No AI explanation generated yet. Analysis cites structural diff paths and prior incident notes only.
          </p>
        )}
      </section>

      <section className={cardClass}>
        {incident.status === "RESOLVED" ? (
          <div className="space-y-2">
            <div className="flex items-center gap-2 text-sm font-medium text-[var(--pg-ok)]">
              <CheckCircle2 className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              <span>Incident resolved</span>
            </div>
            <p className="text-sm text-[var(--pg-text-secondary)]">{incident.resolutionNote || "No resolution note recorded."}</p>
          </div>
        ) : (
          <form onSubmit={handleResolve} className="space-y-3">
            <label className="block space-y-1.5">
              <span className="text-sm font-medium text-[var(--pg-text)]">Resolve incident</span>
              <textarea
                rows={3}
                value={resolutionNote}
                onChange={(e) => setResolutionNote(e.target.value)}
                placeholder="Optional root cause and fix note for similar-incident memory..."
                className="w-full rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-3 py-2 text-sm text-[var(--pg-text)] placeholder:text-[var(--pg-text-muted)]"
              />
            </label>
            <button
              type="submit"
              disabled={resolveIncident.isPending}
              className="min-h-9 rounded-lg bg-[var(--pg-accent)] px-4 text-sm font-medium text-[var(--pg-accent-ink)] hover:opacity-90 disabled:opacity-50"
            >
              {resolveIncident.isPending ? "Resolving..." : "Resolve Incident"}
            </button>
          </form>
        )}
      </section>

      <PostMortemCard incidentId={incident.id} />

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <section className={`${cardClass} space-y-3`}>
          <h2 className="text-base font-medium text-[var(--pg-text)]">Similar past incidents</h2>
          {incident.similarIncidents.length === 0 ? (
            <p className="text-sm text-[var(--pg-text-secondary)]">No similar resolved incidents matched in memory.</p>
          ) : (
            <ul className="divide-y divide-[var(--pg-hairline)]">
              {incident.similarIncidents.map((item) => (
                <li key={item.incidentId} className="space-y-1 py-3 first:pt-0 last:pb-0">
                  <div className="flex items-center justify-between gap-2">
                    <Link to={`/incidents/${item.incidentId}`} className="text-sm font-medium text-[var(--pg-accent)] hover:underline">
                      {item.summary}
                    </Link>
                    <span className="tabular-nums font-mono text-xs text-[var(--pg-text-muted)]">
                      {Math.round(item.similarityScore * 100)}% match
                    </span>
                  </div>
                  <p className="text-xs text-[var(--pg-text-secondary)]">{item.resolutionNote}</p>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className={`${cardClass} space-y-3`}>
          <h2 className="text-base font-medium text-[var(--pg-text)]">Alert deliveries</h2>
          {incident.deliveries.length === 0 ? (
            <p className="text-sm text-[var(--pg-text-secondary)]">No alert deliveries recorded for this incident.</p>
          ) : (
            <ul className="divide-y divide-[var(--pg-hairline)]">
              {incident.deliveries.map((d) => (
                <li key={d.id} className="space-y-1 py-3 text-sm first:pt-0 last:pb-0">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-xs text-[var(--pg-text)]">{d.channelType} · {d.destinationPreview}</span>
                    <span className={`${pillClass} text-[var(--pg-text-secondary)]`}>{d.deliveryStatus}</span>
                  </div>
                  <div className="flex items-center justify-between gap-2 text-xs text-[var(--pg-text-muted)]">
                    <span>{d.detail ?? "Dispatched"}</span>
                    <span className="tabular-nums">{formatDate(d.attemptedAt)}</span>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </div>
  );
}
