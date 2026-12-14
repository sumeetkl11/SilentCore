import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiRequest } from "../../shared/api/apiClient";
import { queryKeys } from "../../shared/api/queryKeys";
import { useUiStore } from "../../shared/store/uiStore";

export type ChaosMode =
  | "HEALTHY_JSON"
  | "HTTP_500"
  | "LATENCY_3S"
  | "SCHEMA_BREAK_MISSING_FIELD"
  | "SCHEMA_BREAK_TYPE_FLIP"
  | "NON_JSON_HTML";

export interface ChaosStateDto {
  mode: ChaosMode;
  targetEndpointUrl: string;
  updatedAt: string;
  totalHits: number;
  lastHitAt: string | null;
  lastStatusCode: number | null;
  lastLatencyMs: number | null;
  expectedJsonPreview: string;
  activeResponsePreview: string;
}

export interface ChaosModeOption {
  mode: ChaosMode;
  label: string;
  description: string;
  impact: string;
}

export const CHAOS_MODES: ChaosModeOption[] = [
  { mode: "HEALTHY_JSON", label: "Healthy JSON", description: "Returns HTTP 200 with expected order and payment JSON structure.", impact: "Baseline / Recovery" },
  { mode: "HTTP_500", label: "HTTP 500", description: "Returns HTTP 500 Internal Server Error on every target request.", impact: "Downtime alert" },
  { mode: "LATENCY_3S", label: "3s latency spike", description: "Delays response by 3,000 ms before returning HTTP 200 JSON.", impact: "Degraded latency" },
  { mode: "SCHEMA_BREAK_MISSING_FIELD", label: "Missing required field", description: "Returns HTTP 200 JSON with a required field omitted.", impact: "Breaking schema drift" },
  { mode: "SCHEMA_BREAK_TYPE_FLIP", label: "Field type flip", description: "Returns HTTP 200 JSON with a field changed to an incompatible type.", impact: "Breaking schema drift" },
  { mode: "NON_JSON_HTML", label: "Non-JSON HTML", description: "Returns HTTP 200 with an HTML error page instead of application/json.", impact: "Silent failure" },
];

const CHAOS_POLL_MS = 5_000;
const visibleChaosPoll = () =>
  typeof document !== "undefined" && document.visibilityState === "visible" ? CHAOS_POLL_MS : false;

export function useChaosState() {
  return useQuery({
    queryKey: queryKeys.chaos.state,
    queryFn: () => apiRequest<ChaosStateDto>("/api/v1/chaos/state"),
    refetchInterval: visibleChaosPoll,
  });
}

export function useUpdateChaosMode() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (mode: ChaosMode) =>
      apiRequest<ChaosStateDto>("/api/v1/chaos/state", {
        method: "PUT",
        body: { mode },
      }),
    onSuccess: (updated) => {
      queryClient.setQueryData<ChaosStateDto>(queryKeys.chaos.state, updated);
      void queryClient.invalidateQueries({ queryKey: queryKeys.chaos.state });
      pushToast("success", `Chaos target switched to ${updated.mode}.`);
    },
    onError: (err) => {
      const msg = err instanceof Error && err.message ? err.message : "Failed to switch chaos mode.";
      pushToast("error", msg);
    },
  });
}
