import { afterEach, describe, expect, it, vi } from "vitest";
import { bucket, evaluateFlag, FlagForgeClient } from "../src/index.js";
import type { ConfigSnapshot } from "../src/index.js";

const config: ConfigSnapshot = {
  environmentId: "env-1",
  version: 3,
  flags: [
    {
      key: "checkout",
      name: "New checkout",
      enabled: true,
      archived: false,
      defaultVariation: "on",
      percentage: 0,
      rolloutSalt: "stable-salt",
      version: 7,
      rules: [
        {
          id: "rule-1",
          priority: 1,
          attribute: "country",
          operator: "EQUALS",
          value: "IN",
          serveVariation: "on",
        },
      ],
    },
  ],
};

function response(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status });
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe("local flag evaluation", () => {
  it("uses configured default when no targeting rule matches", () => {
    expect(evaluateFlag(config, "checkout", { key: "u-1" })).toMatchObject({
      enabled: true,
      value: "on",
      reason: "DEFAULT",
      flagVersion: 7,
      ruleId: null,
    });
  });

  it("returns the first matching rule and its id", () => {
    expect(
      evaluateFlag(config, "checkout", {
        key: "u-1",
        attributes: { country: "IN" },
      }),
    ).toMatchObject({ reason: "RULE_MATCH", ruleId: "rule-1", enabled: true });
  });

  it("keeps off for disabled flags and missing keys", () => {
    const disabled = {
      ...config,
      flags: [{ ...config.flags[0]!, enabled: false }],
    };
    expect(evaluateFlag(disabled, "checkout", { key: "u-1" }).reason).toBe("FLAG_DISABLED");
    expect(evaluateFlag(config, "missing", { key: "u-1" }).reason).toBe("FLAG_NOT_FOUND");
    expect(evaluateFlag(null, "checkout", { key: "u-1" }).reason).toBe("CONFIG_NOT_READY");
  });

  it("produces stable rollout buckets in the backend's 0-9999 range", () => {
    const result = bucket("env-1", "checkout", "salt", "user-1");
    expect(result).toBe(8781);
    expect(result).toBe(bucket("env-1", "checkout", "salt", "user-1"));
    expect(result).toBeGreaterThanOrEqual(0);
    expect(result).toBeLessThan(10_000);
  });

  it("uses the configured rollout percentage for local evaluation", () => {
    const rolloutConfig = {
      ...config,
      flags: [{ ...config.flags[0]!, percentage: 100, rules: [] }],
    };
    expect(evaluateFlag(rolloutConfig, "checkout", { key: "u-1" }).reason)
      .toBe("PERCENTAGE_ROLLOUT");
  });

  it("keeps stable users outside the rollout disabled", () => {
    const rolloutConfig = {
      ...config,
      flags: [{ ...config.flags[0]!, percentage: 1, rules: [] }],
    };
    let userKey = "outside-1-percent";
    while (bucket("env-1", "checkout", "stable-salt", userKey) < 100) {
      userKey += "-next";
    }
    const result = evaluateFlag(rolloutConfig, "checkout", { key: userKey });
    expect(result).toMatchObject({
      enabled: false,
      value: "off",
      reason: "PERCENTAGE_NOT_SELECTED",
    });
  });
});

describe("FlagForgeClient refresh", () => {
  it("sends the SDK key, loads configuration, and keeps last-known-good on failure", async () => {
    const fetcher = vi.fn<typeof fetch>()
      .mockResolvedValueOnce(response(config))
      .mockRejectedValueOnce(new Error("network unavailable"));
    const client = await FlagForgeClient.initialize("sdk-secret", {
      baseUrl: "http://localhost:8080/",
      fetcher,
      maxRetries: 0,
      refreshIntervalMs: 60_000,
    });

    expect(fetcher).toHaveBeenCalledWith(
      "http://localhost:8080/api/v1/sdk/config",
      expect.objectContaining({
        method: "GET",
        headers: { "X-SDK-Key": "sdk-secret" },
      }),
    );
    expect(client.evaluate("checkout", { key: "u-1" }).reason).toBe("DEFAULT");
    await expect(client.refresh()).rejects.toThrow("Unable to refresh");
    expect(client.getConfigVersion()).toBe(3);
    expect(client.evaluate("checkout", { key: "u-1" }).enabled).toBe(true);
    client.close();
  });

  it("does not replace a newer snapshot with an older server response", async () => {
    const fetcher = vi.fn<typeof fetch>()
      .mockResolvedValueOnce(response(config))
      .mockResolvedValueOnce(response({ ...config, version: 2 }));
    const client = await FlagForgeClient.initialize("sdk-secret", {
      baseUrl: "http://localhost:8080",
      fetcher,
      maxRetries: 0,
      refreshIntervalMs: 60_000,
    });
    await client.refresh();
    expect(client.getConfigVersion()).toBe(3);
    client.close();
  });

  it("retries transient errors and rejects invalid credentials", async () => {
    const retryFetcher = vi.fn<typeof fetch>()
      .mockRejectedValueOnce(new Error("temporary"))
      .mockResolvedValueOnce(response(config));
    const client = await FlagForgeClient.initialize("sdk-secret", {
      baseUrl: "http://localhost:8080",
      fetcher: retryFetcher,
      maxRetries: 1,
      retryDelayMs: 0,
      refreshIntervalMs: 60_000,
    });
    expect(retryFetcher).toHaveBeenCalledTimes(2);
    client.close();

    await expect(
      FlagForgeClient.initialize("sdk-secret", {
        baseUrl: "http://localhost:8080",
        fetcher: vi.fn<typeof fetch>().mockResolvedValue(response({}, 401)),
        maxRetries: 2,
        retryDelayMs: 0,
      }),
    ).rejects.toThrow("rejected by the server");
  });
});
