import type { HealthState, IncidentKind, IncidentStatus, PresetMode } from "./types";

export interface MonitorFilters {
  state?: HealthState | "";
  presetMode?: PresetMode | "";
}

export interface IncidentFilters {
  status?: IncidentStatus | "";
  kind?: IncidentKind | "";
}

export const queryKeys = {
  monitors: {
    all: ["monitors"] as const,
    list: (filters?: MonitorFilters) => ["monitors", "list", filters ?? {}] as const,
    detail: (id: string) => ["monitors", "detail", id] as const,
    checks: (id: string, limit = 50) => ["monitors", "checks", id, limit] as const,
    rollups: (id: string, hours = 168) => ["monitors", "rollups", id, hours] as const,
  },
  incidents: {
    all: ["incidents"] as const,
    list: (filters?: IncidentFilters) => ["incidents", "list", filters ?? {}] as const,
    detail: (id: string) => ["incidents", "detail", id] as const,
  },
  alerts: {
    all: ["alerts"] as const,
  },
  scheduler: {
    status: ["scheduler", "status"] as const,
  },
  chaos: {
    state: ["chaos", "state"] as const,
  },
  ai: {
    usage: (days = 30) => ["ai", "usage", days] as const,
  },
} as const;
