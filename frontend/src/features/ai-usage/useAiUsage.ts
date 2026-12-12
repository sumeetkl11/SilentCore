import { useQuery } from "@tanstack/react-query";
import { apiRequest } from "../../shared/api/apiClient";
import { queryKeys } from "../../shared/api/queryKeys";
import type { AiUsageSummaryDto } from "../../shared/api/types";

export function useAiUsage(days = 30) {
  return useQuery({
    queryKey: queryKeys.ai.usage(days),
    queryFn: () =>
      apiRequest<AiUsageSummaryDto>(`/api/v1/ai/usage?days=${encodeURIComponent(String(days))}`),
  });
}
