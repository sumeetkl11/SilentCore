export type HealthState = "UP" | "DEGRADED" | "CONFIRMED_DOWN" | "RECOVERED" | "PAUSED" | "PENDING";

export type DriftSeverity = "NONE" | "LEARNING" | "INFO" | "WARNING" | "BREAKING";

export type CheckOutcome =
  | "SUCCESS"
  | "DEGRADED_LATENCY"
  | "HTTP_ERROR"
  | "TIMEOUT"
  | "NETWORK_ERROR"
  | "SSRF_BLOCKED"
  | "BODY_TOO_LARGE";

export type PresetMode = "STANDARD" | "KEEP_ALIVE_10M";
export type HttpMethod = "GET" | "POST";
export type IncidentKind = "DOWNTIME" | "SCHEMA_DRIFT" | "SSL_EXPIRY";
export type IncidentSeverity = "INFO" | "WARNING" | "BREAKING" | "CRITICAL";
export type IncidentStatus = "OPEN" | "ACKNOWLEDGED" | "RESOLVED";
export type AlertChannelType = "RESEND_EMAIL" | "WEBHOOK";
export type AlertDeliveryStatus = "SENT" | "SUPPRESSED_COOLDOWN" | "FAILED" | "CIRCUIT_OPEN";
export type { ChaosMode, ChaosStateDto } from "../../features/chaos/useChaos";

export interface ProblemDetail {
  type?: string;
  title?: string;
  status: number;
  detail?: string;
  instance?: string;
  errorCode?: string;
  fieldErrors?: Record<string, string>;
}

export interface UserDto {
  id: string;
  email: string;
  displayName: string;
  monitorQuota: number;
  emailVerified?: boolean;
  hasPassword?: boolean;
  oauthProvider?: string | null;
  createdAt: string;
}

export interface AuthSessionDto {
  accessToken: string;
  expiresInSeconds: number;
  user: UserDto;
}

export interface RefreshResponseDto {
  accessToken: string;
  expiresInSeconds: number;
}

export interface ActiveSessionDto {
  id: string;
  userAgent: string | null;
  ipSummary: string | null;
  createdAt: string;
  lastUsedAt: string | null;
  expiresAt: string;
  current: boolean;
}

export interface SchedulerStatusDto {
  schedulerEnabled: boolean;
  activeMonitors?: number;
  updatedAt: string;
}

export interface SchemaBaselineDto {
  id: string;
  monitorId: string;
  version: number;
  sampleCount: number;
  fingerprintSha256: string;
  active: boolean;
  updatedAt: string;
}

export interface CheckResultDto {
  id: number;
  monitorId: string;
  statusCode: number | null;
  latencyMs: number;
  outcome: CheckOutcome;
  driftSeverity: DriftSeverity;
  errorCode: string | null;
  checkedAt: string;
}

export interface CheckRollupDto {
  bucketHour: string;
  totalChecks: number;
  successChecks: number;
  uptimePercent: number;
  p95LatencyMs: number;
}

export interface MonitorSummaryDto {
  id: string;
  name: string;
  targetUrl: string;
  httpMethod: HttpMethod;
  presetMode: PresetMode;
  intervalSeconds: number;
  healthState: HealthState;
  consecutiveFailures: number;
  sslDaysRemaining: number | null;
  paused: boolean;
  driftDetectionEnabled: boolean;
  latestDriftSeverity?: DriftSeverity;
  lastLatencyMs?: number | null;
  nextCheckAt: string;
  groupId?: string | null;
  roleLabel?: string | null;
}

export interface MonitorDetailDto extends MonitorSummaryDto {
  requestBody: string | null;
  headerNamesPreview: string[];
  degradedLatencyMs: number;
  timeoutMs: number;
  activeBaseline: SchemaBaselineDto | null;
  recentRollups: CheckRollupDto[];
}

export interface CreateMonitorRequest {
  name: string;
  targetUrl: string;
  httpMethod: HttpMethod;
  requestBody?: string | null;
  headers?: Record<string, string>;
  presetMode: PresetMode;
  intervalSeconds?: number;
  degradedLatencyMs: number;
  timeoutMs: number;
  driftDetectionEnabled: boolean;
}

export interface BatchCreateMonitorsRequest {
  stackName?: string;
  endpoints: CreateMonitorRequest[];
}

export interface BatchCreateMonitorsResponse {
  created: MonitorDetailDto[];
}

export interface UpdateMonitorRequest extends Partial<CreateMonitorRequest> {
  paused?: boolean;
}

export interface CheckExecutionDto {
  checkResult: CheckResultDto;
  healthState: HealthState;
  driftSeverity: DriftSeverity;
}

export interface StructuralDiffItem {
  path: string;
  changeType: string;
  expectedType: string;
  actualType: string;
  severity: DriftSeverity;
}

export interface StructuralDiffPayload {
  diffFingerprint?: string;
  changes: StructuralDiffItem[];
}

export interface AiExplanationDto {
  summary: string;
  probableImpact: string;
  recommendedChecks: string[];
  evidenceCitations: string[];
}

export interface SimilarIncidentDto {
  incidentId: string;
  summary: string;
  resolutionNote: string;
  similarityScore: number;
  resolvedAt: string;
}

export interface AlertDeliveryDto {
  id: string;
  channelType: AlertChannelType;
  destinationPreview: string;
  deliveryStatus: AlertDeliveryStatus;
  detail: string | null;
  attemptedAt: string;
}

export interface IncidentSummaryDto {
  id: string;
  monitorId: string;
  monitorName?: string;
  kind: IncidentKind;
  severity: IncidentSeverity;
  status: IncidentStatus;
  summary: string;
  openedAt: string;
  resolvedAt: string | null;
}

export interface IncidentDetailDto extends IncidentSummaryDto {
  structuralDiff: StructuralDiffPayload | null;
  aiExplanation: AiExplanationDto | null;
  resolutionNote: string | null;
  similarIncidents: SimilarIncidentDto[];
  deliveries: AlertDeliveryDto[];
}

export interface AlertChannelDto {
  id: string;
  channelType: AlertChannelType;
  destination: string;
  cooldownMinutes: number;
  enabled: boolean;
  createdAt: string;
}


export interface AiUsageLogDto {
  id: string;
  incidentId: string | null;
  operationType: "DRIFT_EXPLAIN" | "INCIDENT_EMBED" | "SIMILARITY_QUERY" | "ASSISTANT_CHAT";
  modelName: string;
  promptTokens: number;
  completionTokens: number;
  latencyMs: number;
  cacheHit: boolean;
  estimatedCostUsd: number;
  createdAt: string;
}

export interface AiUsageSummaryDto {
  totalTokens: number;
  cacheHitRate: number;
  estimatedCostUsd: number;
  logs: AiUsageLogDto[];
}
