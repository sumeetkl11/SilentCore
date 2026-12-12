import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiRequest } from "../../shared/api/apiClient";
import { queryKeys } from "../../shared/api/queryKeys";
import type { AlertChannelDto, AlertChannelType } from "../../shared/api/types";
import { useUiStore } from "../../shared/store/uiStore";

export interface CreateAlertChannelInput {
  channelType: AlertChannelType;
  destination: string;
  cooldownMinutes: number;
}

export interface TestAlertChannelResult {
  deliveryStatus: string;
  message: string;
}

function errorMessage(err: unknown, fallback: string): string {
  return err instanceof Error && err.message ? err.message : fallback;
}

export function useAlertChannels() {
  return useQuery({
    queryKey: queryKeys.alerts.all,
    queryFn: () => apiRequest<AlertChannelDto[]>("/api/v1/alert-channels"),
  });
}

export function useCreateAlertChannel() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (payload: CreateAlertChannelInput) =>
      apiRequest<AlertChannelDto>("/api/v1/alert-channels", {
        method: "POST",
        body: payload,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: queryKeys.alerts.all });
      pushToast("success", "Alert channel added.");
    },
    onError: (err) => {
      pushToast("error", errorMessage(err, "Failed to add alert channel."));
    },
  });
}

export function useTestAlertChannel() {
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (id: string) =>
      apiRequest<TestAlertChannelResult>(`/api/v1/alert-channels/${encodeURIComponent(id)}/test`, {
        method: "POST",
      }),
    onSuccess: (res) => {
      const ok = res.deliveryStatus === "SENT";
      pushToast(ok ? "success" : "info", res.message || `Test result: ${res.deliveryStatus}`);
    },
    onError: (err) => {
      pushToast("error", errorMessage(err, "Test alert dispatch failed."));
    },
  });
}

export function useDeleteAlertChannel() {
  const queryClient = useQueryClient();
  const pushToast = useUiStore((s) => s.pushToast);

  return useMutation({
    mutationFn: (id: string) =>
      apiRequest<void>(`/api/v1/alert-channels/${encodeURIComponent(id)}`, {
        method: "DELETE",
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: queryKeys.alerts.all });
      pushToast("success", "Alert channel removed.");
    },
    onError: (err) => {
      pushToast("error", errorMessage(err, "Failed to remove alert channel."));
    },
  });
}
