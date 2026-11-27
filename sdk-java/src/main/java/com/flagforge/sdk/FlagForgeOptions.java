package com.flagforge.sdk;

import java.time.Duration;

public record FlagForgeOptions(
    Duration refreshInterval,
    Duration connectTimeout,
    Duration readTimeout,
    int maxRetries
) {
    public FlagForgeOptions {
        if (refreshInterval == null) refreshInterval = Duration.ofSeconds(30);
        if (connectTimeout == null) connectTimeout = Duration.ofSeconds(2);
        if (readTimeout == null) readTimeout = Duration.ofSeconds(5);
        if (maxRetries < 0) throw new IllegalArgumentException("maxRetries must not be negative");
    }

    public static FlagForgeOptions defaults() {
        return new FlagForgeOptions(Duration.ofSeconds(30), Duration.ofSeconds(2), Duration.ofSeconds(5), 3);
    }
}
