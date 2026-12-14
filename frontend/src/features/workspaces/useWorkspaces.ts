import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiRequest } from "../../shared/api/apiClient";
import { useWorkspaceStore } from "../../shared/store/workspaceStore";

export type WorkspaceRole = "OWNER" | "EDITOR" | "VIEWER";

export interface WorkspaceDto {
  id: string;
  name: string;
  personal: boolean;
  role: WorkspaceRole;
  memberCount: number;
  createdAt: string;
}

export interface WorkspaceMemberDto {
  userId: string;
  email: string;
  displayName: string;
  role: WorkspaceRole;
  joinedAt: string;
}

export interface InviteDto {
  id: string;
  inviteToken: string;
  invitePath: string;
  invitedEmail: string;
  role: WorkspaceRole;
  expiresAt: string;
}

export interface ActivityLogDto {
  id: string;
  actorUserId: string | null;
  actorName: string;
  actionType: string;
  summary: string;
  occurredAt: string;
}

export interface MonitorGroupDto {
  id: string;
  name: string;
  stackType: string;
  totalMonitors: number;
  upCount: number;
  degradedCount: number;
  downCount: number;
  pendingCount: number;
  createdAt: string;
}

export const workspaceKeys = {
  all: ["workspaces"] as const,
  members: (id: string) => ["workspaces", id, "members"] as const,
  activity: (id: string) => ["workspaces", id, "activity"] as const,
  groups: (wsId: string | null) => ["monitor-groups", wsId ?? "personal"] as const,
};

export function useWorkspacesList() {
  return useQuery({
    queryKey: workspaceKeys.all,
    queryFn: () => apiRequest<WorkspaceDto[]>("/api/v1/workspaces"),
    staleTime: 30_000,
  });
}

export function useActiveWorkspace() {
  const activeId = useWorkspaceStore((s) => s.activeWorkspaceId);
  const { data: list = [] } = useWorkspacesList();
  return list.find((w) => w.id === activeId) ?? list.find((w) => w.personal) ?? list[0] ?? null;
}

export function useCreateWorkspace() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (name: string) =>
      apiRequest<WorkspaceDto>("/api/v1/workspaces", { method: "POST", body: { name } }),
    onSuccess: () => void qc.invalidateQueries({ queryKey: workspaceKeys.all }),
  });
}

export function useWorkspaceMembers(workspaceId: string | null) {
  return useQuery({
    queryKey: workspaceKeys.members(workspaceId ?? ""),
    queryFn: () => apiRequest<WorkspaceMemberDto[]>(`/api/v1/workspaces/${workspaceId}/members`),
    enabled: Boolean(workspaceId),
  });
}

export function useInviteMember(workspaceId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: { email: string; role: "EDITOR" | "VIEWER" }) =>
      apiRequest<InviteDto>(`/api/v1/workspaces/${workspaceId}/invites`, { method: "POST", body: payload }),
    onSuccess: () => void qc.invalidateQueries({ queryKey: workspaceKeys.activity(workspaceId) }),
  });
}

export function useAcceptInvite() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (token: string) =>
      apiRequest<WorkspaceDto>("/api/v1/workspaces/invites/accept", { method: "POST", body: { token } }),
    onSuccess: () => void qc.invalidateQueries({ queryKey: workspaceKeys.all }),
  });
}

export function useUpdateMemberRole(workspaceId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ userId, role }: { userId: string; role: WorkspaceRole }) =>
      apiRequest<WorkspaceMemberDto>(`/api/v1/workspaces/${workspaceId}/members/${userId}`, {
        method: "PUT",
        body: { role },
      }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: workspaceKeys.members(workspaceId) });
      void qc.invalidateQueries({ queryKey: workspaceKeys.activity(workspaceId) });
    },
  });
}

export function useRemoveMember(workspaceId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (userId: string) =>
      apiRequest<void>(`/api/v1/workspaces/${workspaceId}/members/${userId}`, { method: "DELETE" }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: workspaceKeys.members(workspaceId) });
      void qc.invalidateQueries({ queryKey: workspaceKeys.activity(workspaceId) });
    },
  });
}

export function useWorkspaceActivity(workspaceId: string | null) {
  return useQuery({
    queryKey: workspaceKeys.activity(workspaceId ?? ""),
    queryFn: () => apiRequest<ActivityLogDto[]>(`/api/v1/workspaces/${workspaceId}/activity`),
    enabled: Boolean(workspaceId),
    refetchInterval: 15_000,
  });
}

export function useMonitorGroups() {
  const activeId = useWorkspaceStore((s) => s.activeWorkspaceId);
  return useQuery({
    queryKey: workspaceKeys.groups(activeId),
    queryFn: () => apiRequest<MonitorGroupDto[]>("/api/v1/monitor-groups"),
  });
}
