import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError, apiRequest } from "../../shared/api/apiClient";
import { queryKeys, type IncidentFilters } from "../../shared/api/queryKeys";
import type {
  AiExplanationDto,
  IncidentDetailDto,
  IncidentSummaryDto,
  SchemaBaselineDto,
} from "../../shared/api/types";
import { useUiStore } from "../../shared/store/uiStore";

function buildIncidentListPath(filters: IncidentFilters): string {
  const params = new URLSearchParams();
  if (filters.status) params.set("status", filters.status);
  if (filters.kind) params.set("kind", filters.kind);
  const qs = params.toString();
  return qs ? `/api/v1/incidents?${qs}` : "/api/v1/incidents";
}

function errorMessage(err: unknown, fallback: string): string {
  return err instanceof Error && err.message ? err.message : fallback;
}

export function isAiDisabledError(err: unknown): boolean {
  return err instanceof ApiError && (err.status === 503 || err.errorCode === "AI_DISABLED");
}

export function useIncidents(filters: IncidentFilters) {
  return useQuery({
    queryKey: queryKeys.incidents.list(filters),
    queryFn: () => apiRequest<IncidentSummaryDto[]>(buildIncidentListPath(filters)),
    refetchInterval: () =>
      typeof document !== "undefined" && document.visibilityState === "visible" ? 15_000 : false,
  });
}

export function useIncidentDetail(id: string) {
  return useQuery({
    queryKey: queryKeys.incidents.detail(id),
    queryFn: () => apiRequest<IncidentDetailDto>(`/api/v1/incidents/${encodeURIComponent(id)}`),
    enabled: Boolean(id),
  });
}

export function useAcceptBaseline() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: ({ monitorId, incidentId }: { monitorId: string; incidentId: string }) =>
      apiRequest<SchemaBaselineDto>(
        `/api/v1/monitors/${encodeURIComponent(monitorId)}/baseline/accept`,
        { method: "POST", body: { incidentId } },
      ),
    onSuccess: (baseline, vars) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.incidents.detail(vars.incidentId) });
      queryClient.invalidateQueries({ queryKey: queryKeys.incidents.all });
      queryClient.invalidateQueries({ queryKey: queryKeys.monitors.detail(vars.monitorId) });
      queryClient.invalidateQueries({ queryKey: queryKeys.monitors.all });
      pushToast("success", `Promoted schema baseline v${baseline.version}.`);
    },
    onError: (err) => {
      pushToast("error", errorMessage(err, "Failed to accept new schema baseline."));
    },
  });
}

export function useResolveIncident(id: string) {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (resolutionNote?: string) => {
      const note = resolutionNote?.trim();
      return apiRequest<IncidentDetailDto>(`/api/v1/incidents/${encodeURIComponent(id)}/resolve`, {
        method: "POST",
        body: note ? { resolutionNote: note } : {},
      });
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(queryKeys.incidents.detail(id), updated);
      queryClient.invalidateQueries({ queryKey: queryKeys.incidents.all });
      pushToast("success", "Incident marked as resolved.");
    },
    onError: (err) => {
      pushToast("error", errorMessage(err, "Failed to resolve incident."));
    },
  });
}

export function useExplainIncident(id: string) {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: () =>
      apiRequest<AiExplanationDto>(`/api/v1/incidents/${encodeURIComponent(id)}/explain`, {
        method: "POST",
      }),
    onSuccess: (aiExplanation) => {
      queryClient.setQueryData<IncidentDetailDto>(queryKeys.incidents.detail(id), (prev) =>
        prev ? { ...prev, aiExplanation } : prev,
      );
      queryClient.invalidateQueries({ queryKey: queryKeys.ai.usage() });
      pushToast("success", "AI drift explanation generated.");
    },
    onError: (err) => {
      if (isAiDisabledError(err)) {
        pushToast("info", "AI explanation is disabled; core monitoring remains active.");
        return;
      }
      pushToast("error", errorMessage(err, "Failed to generate AI explanation."));
    },
  });
}
