import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiRequest } from "../../shared/api/apiClient";
import { queryKeys } from "../../shared/api/queryKeys";
import type { ChaosMode, ChaosStateDto } from "../../shared/api/types";
import { useUiStore } from "../../shared/store/uiStore";

interface UpdateChaosResponse {
  mode: ChaosMode;
  targetEndpointUrl?: string;
  updatedAt: string;
}

export function useChaosState() {
  return useQuery({
    queryKey: queryKeys.chaos.state,
    queryFn: () => apiRequest<ChaosStateDto>("/api/v1/chaos/state"),
  });
}

export function useUpdateChaosMode() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (mode: ChaosMode) =>
      apiRequest<UpdateChaosResponse>("/api/v1/chaos/state", {
        method: "PUT",
        body: { mode },
      }),
    onSuccess: (updated) => {
      queryClient.setQueryData<ChaosStateDto>(queryKeys.chaos.state, (prev) => ({
        mode: updated.mode,
        targetEndpointUrl: updated.targetEndpointUrl ?? prev?.targetEndpointUrl ?? "",
        updatedAt: updated.updatedAt,
      }));
      queryClient.invalidateQueries({ queryKey: queryKeys.chaos.state });
      pushToast("success", `Chaos target switched to ${updated.mode}.`);
    },
    onError: (err) => {
      const msg = err instanceof Error && err.message ? err.message : "Failed to switch chaos mode.";
      pushToast("error", msg);
    },
  });
}
