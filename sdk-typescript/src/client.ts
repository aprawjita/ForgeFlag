import { evaluateFlag, isConfigSnapshot } from "./evaluation.js";
import type {
  ConfigSnapshot,
  EvaluationResult,
  FlagForgeOptions,
  UserContext,
} from "./types.js";

const DEFAULT_REFRESH_INTERVAL_MS = 30_000;

class ConfigRejectedError extends Error {}

export class FlagForgeClient {
  private config: ConfigSnapshot | null = null;
  private loadedAt: number | null = null;
  private refreshTimer: ReturnType<typeof setInterval> | null = null;
  private closed = false;
  private readonly configUrl: string;
  private readonly fetcher: typeof fetch;
  private readonly refreshIntervalMs: number;
  private readonly maxRetries: number;
  private readonly retryDelayMs: number;

  private constructor(
    private readonly sdkKey: string,
    options: FlagForgeOptions,
  ) {
    if (!sdkKey.trim()) throw new TypeError("SDK key must not be blank");
    if (!options.baseUrl.trim()) throw new TypeError("Base URL must not be blank");
    this.configUrl = `${options.baseUrl.replace(/\/+$/, "")}/api/v1/sdk/config`;
    this.fetcher = options.fetcher ?? globalThis.fetch;
    this.refreshIntervalMs = options.refreshIntervalMs ?? DEFAULT_REFRESH_INTERVAL_MS;
    this.maxRetries = options.maxRetries ?? 2;
    this.retryDelayMs = options.retryDelayMs ?? 100;

    if (this.refreshIntervalMs <= 0 || !Number.isFinite(this.refreshIntervalMs)) {
      throw new RangeError("Refresh interval must be greater than zero");
    }
    if (!Number.isInteger(this.maxRetries) || this.maxRetries < 0) {
      throw new RangeError("Maximum retries must be a non-negative integer");
    }
    if (this.retryDelayMs < 0 || !Number.isFinite(this.retryDelayMs)) {
      throw new RangeError("Retry delay must not be negative");
    }
  }

  static async initialize(
    sdkKey: string,
    options: FlagForgeOptions,
  ): Promise<FlagForgeClient> {
    const client = new FlagForgeClient(sdkKey, options);
    try {
      await client.refresh();
      client.refreshTimer = setInterval(() => {
        void client.refresh().catch(() => {
          // Retain the last-known-good snapshot until a later refresh succeeds.
        });
      }, client.refreshIntervalMs);
      return client;
    } catch (error) {
      client.close();
      throw error;
    }
  }

  evaluate(flagKey: string, user: UserContext): EvaluationResult {
    this.assertOpen();
    return evaluateFlag(this.config, flagKey, user);
  }

  isEnabled(flagKey: string, user: UserContext): boolean {
    return this.evaluate(flagKey, user).enabled;
  }

  async refresh(): Promise<void> {
    this.assertOpen();
    let lastError: unknown;

    for (let attempt = 0; attempt <= this.maxRetries; attempt += 1) {
      try {
        const response = await this.fetcher(this.configUrl, {
          method: "GET",
          headers: { "X-SDK-Key": this.sdkKey },
        });
        if (response.status === 401 || response.status === 403) {
          throw new ConfigRejectedError("SDK configuration was rejected by the server");
        }
        if (!response.ok) {
          throw new Error(`SDK configuration request failed (${response.status})`);
        }

        const next: unknown = await response.json();
        if (!isConfigSnapshot(next)) {
          throw new Error("SDK configuration response has an invalid shape");
        }
        if (this.config === null || next.version >= this.config.version) {
          this.config = next;
          this.loadedAt = Date.now();
        }
        return;
      } catch (error) {
        if (error instanceof ConfigRejectedError) throw error;
        lastError = error;
        if (attempt < this.maxRetries) {
          await delay(this.retryDelayMs * (attempt + 1));
        }
      }
    }

    throw new Error("Unable to refresh FlagForge configuration", { cause: lastError });
  }

  getConfigVersion(): number {
    return this.config?.version ?? 0;
  }

  getConfigAgeMs(): number | null {
    return this.loadedAt === null ? null : Math.max(0, Date.now() - this.loadedAt);
  }

  close(): void {
    if (this.closed) return;
    this.closed = true;
    if (this.refreshTimer !== null) clearInterval(this.refreshTimer);
  }

  private assertOpen(): void {
    if (this.closed) throw new Error("FlagForgeClient is closed");
  }
}

function delay(milliseconds: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, milliseconds));
}
