import { Suspense, useEffect, useState } from "react";
import { Activity, AlertTriangle, Bell, FlaskConical, LogOut, Menu, PauseCircle, PlayCircle, Settings, Sparkles, X } from "lucide-react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { NavLink, Outlet, useNavigate } from "react-router";
import { apiRequest } from "../api/apiClient";
import { queryKeys } from "../api/queryKeys";
import type { SchedulerStatusDto } from "../api/types";
import { useAuthStore } from "../store/authStore";
import { useWorkspaceStore } from "../store/workspaceStore";
import { useUiStore } from "../store/uiStore";
import { WorkspaceSwitcher } from "../../features/workspaces/WorkspaceSwitcher";
import { useRealtimeEvents } from "../realtime/useRealtimeEvents";
import { CommandPalette } from "./CommandPalette";
import { GlobalFooter } from "./GlobalFooter";
import { OfflineBanner } from "./OfflineBanner";
import { SkeletonCard } from "./SkeletonCard";
import { ThemeToggle } from "./ThemeToggle";

const NAV_ITEMS = [
  { to: "/monitors", label: "Monitors", Icon: Activity },
  { to: "/incidents", label: "Incidents", Icon: AlertTriangle },
  { to: "/alerts", label: "Alert channels", Icon: Bell },
  { to: "/chaos", label: "Chaos simulator", Icon: FlaskConical },
  { to: "/assistant", label: "AI assistant", Icon: Sparkles },
  { to: "/settings", label: "Settings", Icon: Settings },
] as const;

const TOAST_TONE = {
  info: "border-[var(--pg-border-strong)] bg-[var(--pg-card)] text-[var(--pg-text)]",
  success: "border-emerald-500/35 bg-[var(--pg-card)] text-[var(--pg-ok)]",
  error: "border-red-500/40 bg-[var(--pg-card)] text-[var(--pg-danger)]",
} as const;

export function AppShell() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const clearSession = useAuthStore((s) => s.clearSession);
  const clearWorkspace = useWorkspaceStore((s) => s.clearWorkspace);
  const toasts = useUiStore((s) => s.toasts);
  const pushToast = useUiStore((s) => s.pushToast);
  const dismissToast = useUiStore((s) => s.dismissToast);
  const [drawerOpen, setDrawerOpen] = useState(false);
  useRealtimeEvents();

  const schedulerQuery = useQuery({
    queryKey: queryKeys.scheduler.status,
    queryFn: () => apiRequest<SchedulerStatusDto>("/api/v1/scheduler/status"),
  });

  const toggleScheduler = useMutation({
    mutationFn: (schedulerEnabled: boolean) =>
      apiRequest<SchedulerStatusDto>("/api/v1/scheduler/status", { method: "PUT", body: { schedulerEnabled } }),
    onSuccess: (next) => {
      queryClient.setQueryData<SchedulerStatusDto>(queryKeys.scheduler.status, (prev) => ({ ...prev, ...next }));
      void queryClient.invalidateQueries({ queryKey: queryKeys.scheduler.status });
      pushToast("info", next.schedulerEnabled ? "Background scheduler active" : "Background scheduler paused");
    },
    onError: (err) => pushToast("error", err instanceof Error ? err.message : "Failed to update scheduler"),
  });

  useEffect(() => {
    if (!drawerOpen) return;
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && setDrawerOpen(false);
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [drawerOpen]);

  const handleSignOut = async () => {
    try {
      await apiRequest<void>("/api/v1/auth/logout", { method: "POST", skipAuth: true });
    } catch {
      // Best-effort revocation; clear local session regardless.
    } finally {
      clearSession();
      clearWorkspace();
      queryClient.clear();
      navigate("/login", { replace: true });
    }
  };

  const schedulerEnabled = schedulerQuery.data?.schedulerEnabled ?? true;

  const sidebar = (
    <div className="flex h-full flex-col justify-between bg-[var(--pg-sidebar)] p-4">
      <div className="space-y-6">
        <div className="flex items-center justify-between px-2 pt-1">
          <div className="flex items-center gap-2.5">
            <Activity className="h-4 w-4 text-[var(--pg-accent)]" strokeWidth={1.5} aria-hidden="true" />
            <span className="text-base font-medium tracking-tight">PulseGuard</span>
          </div>
          <button type="button" onClick={() => setDrawerOpen(false)} aria-label="Close navigation menu" className="rounded-lg p-1.5 text-[var(--pg-text-muted)] hover:bg-[var(--pg-raised)] hover:text-[var(--pg-text)] lg:hidden">
            <X className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
          </button>
        </div>
        <WorkspaceSwitcher />
        <nav aria-label="Primary" className="space-y-1">
          {NAV_ITEMS.map(({ to, label, Icon }) => (
            <NavLink
              key={to}
              to={to}
              onClick={() => setDrawerOpen(false)}
              className={({ isActive }) =>
                `flex min-h-9 items-center gap-2.5 rounded-lg px-2.5 text-sm font-medium transition-colors duration-150 ${
                  isActive ? "bg-[var(--pg-raised)] text-[var(--pg-text)]" : "text-[var(--pg-text-secondary)] hover:bg-[var(--pg-raised)]/60 hover:text-[var(--pg-text)]"
                }`
              }
            >
              <Icon className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>
      </div>
      <div className="space-y-3 border-t border-[var(--pg-hairline)] pt-4">
        {user ? (
          <div className="px-2">
            <p className="truncate text-sm font-medium">{user.displayName}</p>
            <p className="truncate text-xs text-[var(--pg-text-muted)]">{user.email}</p>
          </div>
        ) : null}
        <button type="button" onClick={handleSignOut} className="flex min-h-9 w-full items-center gap-2.5 rounded-lg px-2.5 text-sm font-medium text-[var(--pg-text-secondary)] transition-colors duration-150 hover:bg-[var(--pg-raised)] hover:text-[var(--pg-text)]">
          <LogOut className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
          <span>Sign out</span>
        </button>
      </div>
    </div>
  );

  return (
    <div className="flex min-h-dvh bg-[var(--pg-bg)] text-[var(--pg-text)]">
      <a href="#main-content" className="visually-hidden fixed top-3 left-3 z-50 rounded-lg bg-[var(--pg-accent)] px-3 py-2 text-xs font-medium text-[var(--pg-accent-ink)]">
        Skip to main content
      </a>
      <aside className="hidden w-[240px] shrink-0 border-r border-[var(--pg-hairline)] lg:block">
        <div className="sticky top-0 h-dvh">{sidebar}</div>
      </aside>
      {drawerOpen ? (
        <div className="fixed inset-0 z-40 flex lg:hidden">
          <button type="button" aria-label="Close navigation backdrop" onClick={() => setDrawerOpen(false)} className="fixed inset-0 bg-black/60" />
          <aside className="relative z-10 h-full w-[240px] border-r border-[var(--pg-hairline)]">{sidebar}</aside>
        </div>
      ) : null}
      <div className="flex min-w-0 flex-1 flex-col">
        <OfflineBanner />
        <header className="sticky top-0 z-20 flex min-h-14 items-center justify-between gap-3 border-b border-[var(--pg-hairline)] bg-[var(--pg-bg)]/95 px-4 backdrop-blur-sm lg:px-8">
          <div className="flex items-center gap-3">
            <button type="button" onClick={() => setDrawerOpen(true)} aria-expanded={drawerOpen} aria-label="Open navigation menu" className="flex min-h-9 min-w-9 items-center justify-center rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] lg:hidden">
              <Menu className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
            </button>
            <span className="text-sm font-medium text-[var(--pg-text-secondary)] lg:hidden">PulseGuard</span>
          </div>
          <div className="flex items-center gap-2.5">
            {schedulerQuery.data?.activeMonitors !== undefined ? (
              <span className="tabular-nums hidden text-xs text-[var(--pg-text-muted)] sm:inline">{schedulerQuery.data.activeMonitors} active monitors</span>
            ) : null}
            <CommandPalette />
            <ThemeToggle />
            <button
              type="button"
              role="switch"
              aria-checked={schedulerEnabled}
              disabled={schedulerQuery.isLoading || toggleScheduler.isPending}
              onClick={() => toggleScheduler.mutate(!schedulerEnabled)}
              className={`inline-flex min-h-9 items-center gap-2 rounded-lg border px-3 text-xs font-medium transition-colors duration-150 disabled:opacity-50 ${
                schedulerEnabled ? "border-emerald-500/35 bg-emerald-500/10 text-[var(--pg-ok)]" : "border-amber-500/35 bg-amber-500/10 text-[var(--pg-warn)]"
              }`}
            >
              {schedulerEnabled ? <PlayCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" /> : <PauseCircle className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />}
              <span className="sr-only sm:not-sr-only">{schedulerEnabled ? "Scheduler active" : "Scheduler paused"}</span>
            </button>
          </div>
        </header>
        <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-[1240px] flex-1 px-4 py-6 outline-none lg:px-8">
          <Suspense fallback={<SkeletonCard count={3} />}>
            <Outlet />
          </Suspense>
        </main>
        <GlobalFooter />
      </div>
      {toasts.length > 0 ? (
        <div aria-live="polite" className="fixed right-4 bottom-4 z-50 flex w-[min(360px,calc(100vw-32px))] flex-col gap-2">
          {toasts.map((toast) => (
            <div key={toast.id} className={`flex items-center justify-between gap-3 rounded-xl border px-3.5 py-2.5 text-sm shadow-lg ${TOAST_TONE[toast.tone]}`}>
              <span>{toast.message}</span>
              <button type="button" aria-label="Dismiss notification" onClick={() => dismissToast(toast.id)} className="rounded p-1 text-[var(--pg-text-muted)] hover:text-[var(--pg-text)]">
                <X className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
              </button>
            </div>
          ))}
        </div>
      ) : null}
    </div>
  );
}
