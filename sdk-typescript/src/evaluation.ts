import { createHash } from "node:crypto";
import type {
  ConfigSnapshot,
  EvaluationResult,
  FlagSnapshot,
  RuleSnapshot,
  UserContext,
} from "./types.js";

const disabledResult = (flagVersion: number): EvaluationResult => ({
  enabled: false,
  value: "off",
  reason: "FLAG_DISABLED",
  flagVersion,
  ruleId: null,
});

export function evaluateFlag(
  config: ConfigSnapshot | null,
  flagKey: string,
  user: UserContext,
): EvaluationResult {
  if (!config) {
    return {
      enabled: false,
      value: "off",
      reason: "CONFIG_NOT_READY",
      flagVersion: 0,
      ruleId: null,
    };
  }

  const flag = config.flags.find((candidate) => candidate.key === flagKey);
  if (!flag) {
    return {
      enabled: false,
      value: "off",
      reason: "FLAG_NOT_FOUND",
      flagVersion: config.version,
      ruleId: null,
    };
  }

  if (flag.archived || !flag.enabled) return disabledResult(flag.version);

  for (const rule of flag.rules) {
    if (matchesRule(rule, user)) {
      return {
        enabled: rule.serveVariation.toLowerCase() !== "off",
        value: rule.serveVariation,
        reason: "RULE_MATCH",
        flagVersion: flag.version,
        ruleId: rule.id,
      };
    }
  }

  if (
    flag.percentage > 0
  ) {
    if (
      bucket(config.environmentId, flag.key, flag.rolloutSalt, user.key) <
        flag.percentage * 100
    ) {
      return {
        enabled: flag.defaultVariation.toLowerCase() !== "off",
        value: flag.defaultVariation,
        reason: "PERCENTAGE_ROLLOUT",
        flagVersion: flag.version,
        ruleId: null,
      };
    }

    return {
      enabled: false,
      value: "off",
      reason: "PERCENTAGE_NOT_SELECTED",
      flagVersion: flag.version,
      ruleId: null,
    };
  }

  return {
    enabled: flag.defaultVariation.toLowerCase() !== "off",
    value: flag.defaultVariation,
    reason: "DEFAULT",
    flagVersion: flag.version,
    ruleId: null,
  };
}

export function bucket(
  environmentId: string,
  flagKey: string,
  salt: string,
  userKey: string,
): number {
  const stableUserKey = userKey.trim() ? userKey : "anonymous";
  const tuple = `${environmentId}.${flagKey}.${salt}.${stableUserKey}`;
  const digest = createHash("sha256").update(tuple, "utf8").digest();
  const value =
    (((digest[0] ?? 0) & 0xff) << 24) |
    (((digest[1] ?? 0) & 0xff) << 16) |
    (((digest[2] ?? 0) & 0xff) << 8) |
    ((digest[3] ?? 0) & 0xff);
  return (value >>> 0) % 10_000;
}

function matchesRule(rule: RuleSnapshot, user: UserContext): boolean {
  let actual = user.attributes?.[rule.attribute];
  if (actual === undefined && (rule.attribute === "key" || rule.attribute === "user.key")) {
    actual = user.key;
  }

  switch (rule.operator.toUpperCase()) {
    case "EQUALS":
      return actual !== undefined && actual === rule.value;
    case "NOT_EQUALS":
      return actual !== undefined && actual !== rule.value;
    case "IN_LIST":
      return actual !== undefined &&
        (rule.value ?? "").split(",").map((value) => value.trim()).includes(actual);
    case "EXISTS":
      return actual !== undefined && actual.trim().length > 0;
    default:
      return false;
  }
}

export function isConfigSnapshot(value: unknown): value is ConfigSnapshot {
  if (!value || typeof value !== "object") return false;
  const config = value as Partial<ConfigSnapshot>;
  return (
    typeof config.environmentId === "string" &&
    typeof config.version === "number" &&
    Number.isFinite(config.version) &&
    Array.isArray(config.flags) &&
    config.flags.every(isFlagSnapshot)
  );
}

function isFlagSnapshot(value: unknown): value is FlagSnapshot {
  if (!value || typeof value !== "object") return false;
  const flag = value as Partial<FlagSnapshot>;
  return (
    typeof flag.key === "string" &&
    typeof flag.name === "string" &&
    typeof flag.enabled === "boolean" &&
    typeof flag.archived === "boolean" &&
    typeof flag.defaultVariation === "string" &&
    typeof flag.percentage === "number" &&
    typeof flag.rolloutSalt === "string" &&
    typeof flag.version === "number" &&
    Array.isArray(flag.rules) &&
    flag.rules.every(isRuleSnapshot)
  );
}

function isRuleSnapshot(value: unknown): value is RuleSnapshot {
  if (!value || typeof value !== "object") return false;
  const rule = value as Partial<RuleSnapshot>;
  return (
    typeof rule.id === "string" &&
    typeof rule.priority === "number" &&
    typeof rule.attribute === "string" &&
    typeof rule.operator === "string" &&
    (typeof rule.value === "string" || rule.value === null) &&
    typeof rule.serveVariation === "string"
  );
}
