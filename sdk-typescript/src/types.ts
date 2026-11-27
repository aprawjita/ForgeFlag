export interface RuleSnapshot {
  id: string;
  priority: number;
  attribute: string;
  operator: string;
  value: string | null;
  serveVariation: string;
}

export interface FlagSnapshot {
  key: string;
  name: string;
  enabled: boolean;
  archived: boolean;
  defaultVariation: string;
  percentage: number;
  rolloutSalt: string;
  version: number;
  rules: RuleSnapshot[];
}

export interface ConfigSnapshot {
  environmentId: string;
  version: number;
  flags: FlagSnapshot[];
}

export interface UserContext {
  key: string;
  attributes?: Readonly<Record<string, string>>;
}

export type EvaluationReason =
  | "CONFIG_NOT_READY"
  | "FLAG_NOT_FOUND"
  | "FLAG_DISABLED"
  | "RULE_MATCH"
  | "PERCENTAGE_ROLLOUT"
  | "PERCENTAGE_NOT_SELECTED"
  | "DEFAULT";

export interface EvaluationResult {
  enabled: boolean;
  value: string;
  reason: EvaluationReason;
  flagVersion: number;
  ruleId: string | null;
}

export interface FlagForgeOptions {
  baseUrl: string;
  refreshIntervalMs?: number;
  maxRetries?: number;
  retryDelayMs?: number;
  fetcher?: typeof fetch;
}
