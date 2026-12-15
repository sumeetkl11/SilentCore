import { useAuthStore } from "../store/authStore";
import { useWorkspaceStore } from "../store/workspaceStore";
import type { ProblemDetail, RefreshResponseDto } from "./types";

export class ApiError extends Error {
  readonly status: number;
  readonly problem: ProblemDetail | null;
  readonly errorCode: string | undefined;
  readonly fieldErrors: Record<string, string> | undefined;

  constructor(message: string, status: number, problem: ProblemDetail | null = null) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.problem = problem;
    this.errorCode = problem?.errorCode;
    this.fieldErrors = problem?.fieldErrors;
  }
}

export interface ApiRequestOptions extends Omit<RequestInit, "body"> {
  body?: unknown;
  skipAuth?: boolean;
}

const AUTH_SKIP_REFRESH_PATHS = new Set([
  "/api/v1/auth/login",
  "/api/v1/auth/register",
  "/api/v1/auth/refresh",
  "/api/v1/auth/logout",
]);

function shouldAttemptRefresh(path: string, skipAuth?: boolean): boolean {
  if (skipAuth) return false;
  const cleanPath = path.split("?")[0] ?? path;
  return !AUTH_SKIP_REFRESH_PATHS.has(cleanPath);
}

let inflightRefresh: Promise<string | null> | null = null;

async function performRefresh(): Promise<string | null> {
  const { updateTokens, clearSession } = useAuthStore.getState();

  try {
    const response = await fetch("/api/v1/auth/refresh", {
      method: "POST",
      credentials: "include",
    });
    if (!response.ok) {
      if (response.status === 400 || response.status === 401 || response.status === 403) {
        clearSession();
      }
      return null;
    }
    const data = (await response.json()) as RefreshResponseDto;
    updateTokens(data);
    return data.accessToken;
  } catch {
    return null;
  }
}

export function refreshAccessTokenOnce(): Promise<string | null> {
  if (!inflightRefresh) {
    inflightRefresh = performRefresh().finally(() => {
      inflightRefresh = null;
    });
  }
  return inflightRefresh;
}

async function parseError(response: Response): Promise<ApiError> {
  const contentType = response.headers.get("content-type") ?? "";
  if (contentType.includes("json")) {
    try {
      const problem = (await response.json()) as ProblemDetail;
      const message = problem.detail ?? problem.title ?? `Request failed (${response.status})`;
      return new ApiError(message, response.status, problem);
    } catch {
      return new ApiError(`Request failed (${response.status})`, response.status);
    }
  }
  return new ApiError(response.statusText || `Request failed (${response.status})`, response.status);
}

async function sendFetch(
  path: string,
  options: ApiRequestOptions,
  token: string | null,
): Promise<Response> {
  const headers = new Headers(options.headers);
  if (options.body !== undefined && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  if (token && !options.skipAuth) {
    headers.set("Authorization", `Bearer ${token}`);
    const wsId = useWorkspaceStore.getState().activeWorkspaceId;
    if (wsId && !headers.has("X-Workspace-Id")) {
      headers.set("X-Workspace-Id", wsId);
    }
  }

  return fetch(path, {
    ...options,
    credentials: "include",
    headers,
    signal: options.signal ?? AbortSignal.timeout(25_000),
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  });
}

export async function apiRequest<T>(
  path: string,
  options: ApiRequestOptions = {},
): Promise<T> {
  const initialToken = options.skipAuth ? null : useAuthStore.getState().accessToken;
  let response = await sendFetch(path, options, initialToken);

  if (response.status === 401 && shouldAttemptRefresh(path, options.skipAuth)) {
    const currentToken = useAuthStore.getState().accessToken;
    const newToken =
      currentToken && currentToken !== initialToken
        ? currentToken
        : await refreshAccessTokenOnce();
    if (newToken) {
      response = await sendFetch(path, options, newToken);
    }
  }

  if (!response.ok) {
    throw await parseError(response);
  }

  if (response.status === 204 || response.headers.get("content-length") === "0") {
    return undefined as T;
  }

  return (await response.json()) as T;
}
