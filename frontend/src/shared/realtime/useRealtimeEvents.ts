import { useEffect } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { queryKeys } from "../api/queryKeys";
import { useAuthStore } from "../store/authStore";
import { useWorkspaceStore } from "../store/workspaceStore";

export function useRealtimeEvents(): void {
  const accessToken = useAuthStore((s) => s.accessToken);
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId);
  const qc = useQueryClient();

  useEffect(() => {
    if (!accessToken) return;
    const ctrl = new AbortController();
    const headers: Record<string, string> = { Authorization: `Bearer ${accessToken}` };
    if (activeWorkspaceId) headers["X-Workspace-Id"] = activeWorkspaceId;

    const connect = async () => {
      try {
        const res = await fetch("/api/v1/stream/events", { headers, signal: ctrl.signal });
        if (!res.ok || !res.body) return;
        const reader = res.body.getReader();
        const decoder = new TextDecoder();
        let buffer = "";
        while (!ctrl.signal.aborted) {
          const { done, value } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });
          const frames = buffer.split("\n\n");
          buffer = frames.pop() ?? "";
          if (frames.some((f) => f.includes("event:monitor-update") || f.includes("event: monitor-update"))) {
            void qc.invalidateQueries({ queryKey: queryKeys.monitors.all });
            void qc.invalidateQueries({ queryKey: queryKeys.incidents.all });
          }
        }
      } catch {
        // Silent reconnect / fail-open when stream is offline or aborted
      }
    };

    void connect();
    return () => ctrl.abort();
  }, [accessToken, activeWorkspaceId, qc]);
}
