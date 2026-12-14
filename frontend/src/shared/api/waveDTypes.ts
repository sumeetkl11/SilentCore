export interface JourneyStepDto {
  name: string;
  targetUrl: string;
  httpMethod: "GET" | "POST";
  requestBody?: string | null;
  expectedStatus?: number | null;
}

export interface DailySlaBucketDto {
  day: string;
  totalChecks: number;
  successChecks: number;
  uptimePercent: number;
  maxP95LatencyMs: number;
}

export interface SlaReportDto {
  monitorId: string;
  windowDays: number;
  totalChecks: number;
  successChecks: number;
  uptimePercent: number;
  avgP95LatencyMs: number;
  maxP95LatencyMs: number;
  incidentCount: number;
  dailyBuckets: DailySlaBucketDto[];
}

export interface PublicMonitorStatusDto {
  id: string;
  name: string;
  roleLabel?: string | null;
  healthState: string;
  uptimePct24h: number;
  sslDaysRemaining?: number | null;
}

export interface PublicStatusPageDto {
  workspaceName: string;
  publicSlug: string;
  overallStatus: "OPERATIONAL" | "DEGRADED" | "MAJOR_OUTAGE";
  overallUptimePct: number;
  generatedAt: string;
  monitors: PublicMonitorStatusDto[];
}

export interface StatusPageSettingsDto {
  publicSlug: string | null;
  enabled: boolean;
}

export interface PostMortemDto {
  incidentId: string;
  markdown: string;
  aiGenerated: boolean;
  generatedAt: string;
}

export interface DeployKeySummaryDto {
  id: string;
  label: string;
  keyPrefix: string;
  lastUsedAt: string | null;
  createdAt: string;
}

export interface CreatedDeployKeyDto {
  id: string;
  label: string;
  keyPrefix: string;
  rawToken: string;
  createdAt: string;
}
