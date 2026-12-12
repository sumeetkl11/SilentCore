import { useAuthStore } from "../store/authStore";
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

let inflightRefresh: Promise<string | null> | null = null;

async function performRefresh(): Promise<string | null> {
  const { refreshToken, updateTokens, clearSession } = useAuthStore.getState();
  if (!refreshToken) {
    clearSession();
    return null;
  }

  try {
    const response = await fetch("/api/v1/auth/refresh", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken }),
    });
    if (!response.ok) {
      clearSession();
      return null;
    }
    const data = (await response.json()) as RefreshResponseDto;
    updateTokens(data);
    return data.accessToken;
  } catch {
    clearSession();
    return null;
  }
}

function refreshAccessTokenOnce(): Promise<string | null> {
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
  }

  return fetch(path, {
    ...options,
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  });
}

export async function apiRequest<T>(
  path: string,
  options: ApiRequestOptions = {},
): Promise<T> {
  const initialToken = options.skipAuth ? null : useAuthStore.getState().accessToken;
  let response = await sendFetch(path, options, initialToken);

  if (response.status === 401 && !options.skipAuth && !path.startsWith("/api/v1/auth/")) {
    const newToken = await refreshAccessTokenOnce();
    if (newToken) {
      response = await sendFetch(path, options, newToken);
    }
  }

  if (!response.ok) {
    throw await parseError(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await response.json()) as T;
}
