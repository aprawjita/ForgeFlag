export interface Organization {
  id: string;
  name: string;
  slug: string;
}

export interface Project {
  id: string;
  organizationId: string;
  name: string;
  key: string;
}

export interface Environment {
  id: string;
  projectId: string;
  name: string;
  key: string;
  configVersion: number;
}

export interface EnvironmentResponse {
  environment: Environment;
  sdkKey: string;
}

export interface FeatureFlag {
  id: string;
  environmentId: string;
  key: string;
  name: string;
  description: string | null;
  enabled: boolean;
  archived: boolean;
  defaultVariation: string;
  percentage: number;
  version: number;
}

export interface AuditEntry {
  id: string;
  organizationId: string;
  actorId: string | null;
  action: string;
  resourceType: string;
  resourceId: string;
  beforeSummary: string | null;
  afterSummary: string | null;
  createdAt: string;
}

interface RequestOptions extends RequestInit {
  token?: string | null;
}

export async function apiRequest<T>(
  path: string,
  options: RequestOptions = {},
): Promise<T> {
  const { token, headers, ...init } = options;
  const response = await fetch(`/api/v1${path}`, {
    ...init,
    headers: {
      Accept: "application/json",
      ...(init.body ? { "Content-Type": "application/json" } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
  });

  const body: unknown = await response.json().catch(() => null);
  if (!response.ok) {
    const message =
      typeof body === "object" &&
      body !== null &&
      "message" in body &&
      typeof body.message === "string"
        ? body.message
        : `Request failed (${response.status})`;
    throw new Error(message);
  }
  return body as T;
}

export function jsonBody(value: unknown): string {
  return JSON.stringify(value);
}
