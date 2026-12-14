import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiRequest } from "../../shared/api/apiClient";
import { queryKeys, type MonitorFilters } from "../../shared/api/queryKeys";
import type {
  BatchCreateMonitorsRequest,
  BatchCreateMonitorsResponse,
  CheckExecutionDto,
  CheckResultDto,
  CheckRollupDto,
  CreateMonitorRequest,
  MonitorDetailDto,
  MonitorSummaryDto,
  UpdateMonitorRequest,
} from "../../shared/api/types";
import { useUiStore } from "../../shared/store/uiStore";

const POLL_MS = 15_000;
const visiblePollInterval = () =>
  typeof document !== "undefined" && document.visibilityState === "visible" ? POLL_MS : false;

function buildMonitorQuery(filters?: MonitorFilters): string {
  const params = new URLSearchParams();
  if (filters?.state) params.set("state", filters.state);
  if (filters?.presetMode) params.set("presetMode", filters.presetMode);
  const qs = params.toString();
  return qs ? `/api/v1/monitors?${qs}` : "/api/v1/monitors";
}

export function useMonitorsList(filters?: MonitorFilters) {
  return useQuery({
    queryKey: queryKeys.monitors.list(filters),
    queryFn: () => apiRequest<MonitorSummaryDto[]>(buildMonitorQuery(filters)),
    refetchInterval: visiblePollInterval,
  });
}

export function useMonitorDetail(id: string) {
  return useQuery({
    queryKey: queryKeys.monitors.detail(id),
    queryFn: () => apiRequest<MonitorDetailDto>(`/api/v1/monitors/${id}`),
    enabled: Boolean(id),
    refetchInterval: visiblePollInterval,
  });
}

export function useMonitorChecks(id: string, limit = 50) {
  return useQuery({
    queryKey: queryKeys.monitors.checks(id, limit),
    queryFn: () => apiRequest<CheckResultDto[]>(`/api/v1/monitors/${id}/checks?limit=${limit}`),
    enabled: Boolean(id),
    refetchInterval: visiblePollInterval,
  });
}

export function useMonitorRollups(id: string, hours = 48) {
  return useQuery({
    queryKey: queryKeys.monitors.rollups(id, hours),
    queryFn: () => apiRequest<CheckRollupDto[]>(`/api/v1/monitors/${id}/rollups?hours=${hours}`),
    enabled: Boolean(id),
  });
}

export function useCreateMonitor() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (payload: CreateMonitorRequest) =>
      apiRequest<MonitorDetailDto>("/api/v1/monitors", {
        method: "POST",
        body: payload,
      }),
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.monitors.all });
      void queryClient.invalidateQueries({ queryKey: queryKeys.scheduler.status });
      pushToast("success", `Monitor "${created.name}" created`);
    },
  });
}

export function useCreateMonitorBatch() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (payload: BatchCreateMonitorsRequest) =>
      apiRequest<BatchCreateMonitorsResponse>("/api/v1/monitors/batch", {
        method: "POST",
        body: payload,
      }),
    onSuccess: (res) => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.monitors.all });
      void queryClient.invalidateQueries({ queryKey: queryKeys.scheduler.status });
      const count = res.created.length;
      pushToast("success", `Created ${count} monitor${count === 1 ? "" : "s"} in stack`);
    },
  });
}

export function useUpdateMonitor() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: UpdateMonitorRequest }) =>
      apiRequest<MonitorDetailDto>(`/api/v1/monitors/${id}`, {
        method: "PUT",
        body: payload,
      }),
    onSuccess: (updated) => {
      queryClient.setQueryData(queryKeys.monitors.detail(updated.id), updated);
      void queryClient.invalidateQueries({ queryKey: queryKeys.monitors.all });
      void queryClient.invalidateQueries({ queryKey: queryKeys.scheduler.status });
      pushToast("info", `Monitor "${updated.name}" updated`);
    },
    onError: (err) => {
      pushToast("error", err instanceof Error ? err.message : "Failed to update monitor");
    },
  });
}

export function useDeleteMonitor() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (id: string) =>
      apiRequest<void>(`/api/v1/monitors/${id}`, {
        method: "DELETE",
      }),
    onSuccess: (_res, id) => {
      queryClient.removeQueries({ queryKey: queryKeys.monitors.detail(id) });
      void queryClient.invalidateQueries({ queryKey: queryKeys.monitors.all });
      void queryClient.invalidateQueries({ queryKey: queryKeys.scheduler.status });
      pushToast("info", "Monitor deleted");
    },
    onError: (err) => {
      pushToast("error", err instanceof Error ? err.message : "Failed to delete monitor");
    },
  });
}

export function useCheckNow() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (id: string) =>
      apiRequest<CheckExecutionDto>(`/api/v1/monitors/${id}/check-now`, {
        method: "POST",
      }),
    onSuccess: (result, id) => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.monitors.all });
      void queryClient.invalidateQueries({ queryKey: queryKeys.monitors.detail(id) });
      void queryClient.invalidateQueries({ queryKey: queryKeys.monitors.checks(id) });
      pushToast(
        "info",
        `Check complete: ${result.checkResult.outcome} (${result.checkResult.latencyMs} ms)`,
      );
    },
    onError: (err) => {
      pushToast("error", err instanceof Error ? err.message : "Manual check failed");
    },
  });
}

export function formatInterval(seconds: number, presetMode: "STANDARD" | "KEEP_ALIVE_10M"): string {
  if (presetMode === "KEEP_ALIVE_10M") return "10m Keep-Alive";
  if (seconds < 60) return `${seconds}s`;
  if (seconds % 3600 === 0) return `${seconds / 3600}h`;
  if (seconds % 60 === 0) return `${seconds / 60}m`;
  return `${seconds}s`;
}

export function formatTimestamp(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  });
}