import { create } from "zustand";
import type { HealthState, PresetMode } from "../api/types";

export interface ToastNotice {
  id: string;
  tone: "info" | "success" | "error";
  message: string;
}

interface UiState {
  healthStateFilter: HealthState | "";
  presetFilter: PresetMode | "";
  searchQuery: string;
  createMonitorOpen: boolean;
  toasts: ToastNotice[];
  setHealthStateFilter: (state: HealthState | "") => void;
  setPresetFilter: (preset: PresetMode | "") => void;
  setSearchQuery: (query: string) => void;
  setCreateMonitorOpen: (open: boolean) => void;
  pushToast: (tone: ToastNotice["tone"], message: string) => void;
  dismissToast: (id: string) => void;
}

export const useUiStore = create<UiState>()((set) => ({
  healthStateFilter: "",
  presetFilter: "",
  searchQuery: "",
  createMonitorOpen: false,
  toasts: [],
  setHealthStateFilter: (healthStateFilter) => set({ healthStateFilter }),
  setPresetFilter: (presetFilter) => set({ presetFilter }),
  setSearchQuery: (searchQuery) => set({ searchQuery }),
  setCreateMonitorOpen: (createMonitorOpen) => set({ createMonitorOpen }),
  pushToast: (tone, message) =>
    set((state) => ({
      toasts: [...state.toasts.slice(-3), { id: crypto.randomUUID(), tone, message }],
    })),
  dismissToast: (id) =>
    set((state) => ({
      toasts: state.toasts.filter((toast) => toast.id !== id),
    })),
}));
