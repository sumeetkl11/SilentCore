import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiRequest } from "../../shared/api/apiClient";
import { queryKeys } from "../../shared/api/queryKeys";
import type { AiUsageSummaryDto } from "../../shared/api/types";
import { useUiStore } from "../../shared/store/uiStore";

export type AssistantMode = "INCIDENT_QA" | "HELP_GUIDE";

export interface AiKeyStatusDto {
  configured: boolean;
  maskedKey: string | null;
}

export interface AssistantRequest {
  mode: AssistantMode;
  incidentId?: string | null;
  question: string;
}

export interface AssistantResponse {
  answer: string;
  mode: AssistantMode;
  incidentId: string | null;
  modelName: string;
  usedByokKey: boolean;
  dailyRemaining: number | null;
  citations: string[];
}

const AI_KEY_QUERY_KEY = ["settings", "ai-key"] as const;

export function useAiUsage(days = 30) {
  return useQuery({
    queryKey: queryKeys.ai.usage(days),
    queryFn: () =>
      apiRequest<AiUsageSummaryDto>(`/api/v1/ai/usage?days=${encodeURIComponent(String(days))}`),
  });
}

export function useAiKeyStatus() {
  return useQuery({
    queryKey: AI_KEY_QUERY_KEY,
    queryFn: () => apiRequest<AiKeyStatusDto>("/api/v1/settings/ai-key"),
  });
}

export function useSaveAiKey() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (apiKey: string) =>
      apiRequest<AiKeyStatusDto>("/api/v1/settings/ai-key", {
        method: "PUT",
        body: { apiKey },
      }),
    onSuccess: (status) => {
      queryClient.setQueryData(AI_KEY_QUERY_KEY, status);
      pushToast("success", "Gemini BYOK key encrypted and saved.");
    },
    onError: (err) => {
      pushToast("error", err instanceof Error ? err.message : "Failed to save Gemini API key.");
    },
  });
}

export function useDeleteAiKey() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: () => apiRequest<void>("/api/v1/settings/ai-key", { method: "DELETE" }),
    onSuccess: () => {
      queryClient.setQueryData<AiKeyStatusDto>(AI_KEY_QUERY_KEY, {
        configured: false,
        maskedKey: null,
      });
      pushToast("info", "Saved Gemini API key removed.");
    },
    onError: (err) => {
      pushToast("error", err instanceof Error ? err.message : "Failed to remove Gemini API key.");
    },
  });
}

export function useAskAssistant() {
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (payload: AssistantRequest) =>
      apiRequest<AssistantResponse>("/api/v1/ai/assistant", {
        method: "POST",
        body: payload,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["ai", "usage"] });
    },
  });
}
