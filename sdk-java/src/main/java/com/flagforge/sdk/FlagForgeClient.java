package com.flagforge.sdk;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class FlagForgeClient implements AutoCloseable {
    private final String sdkKey;
    private final URI configUri;
    private final FlagForgeOptions options;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile ConfigSnapshot current;
    private Instant currentLoadedAt;
    private final ScheduledExecutorService scheduler;
    private volatile boolean closed;

    private FlagForgeClient(String sdkKey, String baseUrl, FlagForgeOptions options) {
        if (sdkKey == null || sdkKey.isBlank()) throw new IllegalArgumentException("SDK key must not be blank");
        this.sdkKey = sdkKey;
        this.options = options == null ? FlagForgeOptions.defaults() : options;
        this.configUri = URI.create(baseUrl.endsWith("/") ? baseUrl + "api/v1/sdk/config" : baseUrl + "/api/v1/sdk/config");
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(this.options.connectTimeout())
            .build();
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "flagforge-sdk-refresh");
            thread.setDaemon(true);
            return thread;
        });
    }

    public static FlagForgeClient initialize(String environmentSdkKey, String baseUrl, FlagForgeOptions options) {
        FlagForgeClient client = new FlagForgeClient(environmentSdkKey, baseUrl, options);
        client.refresh();
        client.scheduler.scheduleAtFixedRate(
            client::refreshSafely,
            client.options.refreshInterval().toMillis(),
            client.options.refreshInterval().toMillis(),
            TimeUnit.MILLISECONDS
        );
        return client;
    }

    public static FlagForgeClient initialize(String environmentSdkKey, String baseUrl) {
        return initialize(environmentSdkKey, baseUrl, FlagForgeOptions.defaults());
    }

    public EvaluationResult evaluate(String flagKey, UserContext user) {
        if (closed) throw new IllegalStateException("FlagForgeClient is closed");
        if (current == null) return new EvaluationResult(false, "off", "CONFIG_NOT_READY", 0, null);
        ConfigSnapshot.FlagSnapshot flag = current.flags().stream()
            .filter(candidate -> candidate.key().equals(flagKey))
            .findFirst()
            .orElse(null);
        if (flag == null) return new EvaluationResult(false, "off", "FLAG_NOT_FOUND", current.version(), null);
        if (flag.archived() || !flag.enabled()) {
            return new EvaluationResult(false, "off", "FLAG_DISABLED", flag.version(), null);
        }
        for (ConfigSnapshot.RuleSnapshot rule : flag.rules()) {
            if (matches(rule, user)) {
                boolean enabled = !"off".equalsIgnoreCase(rule.serveVariation());
                return new EvaluationResult(enabled, rule.serveVariation(), "RULE_MATCH", flag.version(), rule.id());
            }
        }
        if (flag.percentage() > 0) {
            int bucket = bucket(currentVersionEnvironmentId(), flag.key(), flag.rolloutSalt(), user.key());
            if (bucket < flag.percentage() * 100) {
                boolean enabled = !"off".equalsIgnoreCase(flag.defaultVariation());
                return new EvaluationResult(enabled, flag.defaultVariation(), "PERCENTAGE_ROLLOUT", flag.version(), null);
            }
            return new EvaluationResult(false, "off", "PERCENTAGE_NOT_SELECTED", flag.version(), null);
        }
        boolean enabled = !"off".equalsIgnoreCase(flag.defaultVariation());
        return new EvaluationResult(enabled, flag.defaultVariation(), "DEFAULT", flag.version(), null);
    }

    public boolean isEnabled(String flagKey, UserContext user) {
        return evaluate(flagKey, user).enabled();
    }

    public synchronized void refresh() {
        for (int attempt = 0; attempt <= options.maxRetries(); attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder(configUri)
                    .timeout(options.readTimeout())
                    .header("X-SDK-Key", sdkKey)
                    .GET()
                    .build();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    ConfigSnapshot next = objectMapper.readValue(response.body(), ConfigSnapshot.class);
                    if (current == null || next.version() >= current.version()) {
                        current = next;
                        currentLoadedAt = Instant.now();
                    }
                    return;
                }
                if (response.statusCode() == 401 || response.statusCode() == 403) {
                    throw new IllegalStateException("SDK configuration was rejected by the server");
                }
            } catch (IOException | InterruptedException exception) {
                if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
                if (attempt == options.maxRetries()) throw new IllegalStateException("Unable to refresh FlagForge configuration", exception);
            }
            if (attempt < options.maxRetries()) sleepBackoff(attempt);
        }
    }

    public long getConfigVersion() {
        return current == null ? 0 : current.version();
    }

    public Duration getConfigAge() {
        return currentLoadedAt == null ? Duration.ofMillis(-1) : Duration.between(currentLoadedAt, Instant.now());
    }

    @Override
    public void close() {
        closed = true;
        scheduler.shutdownNow();
    }

    private void refreshSafely() {
        if (closed) return;
        try {
            refresh();
        } catch (RuntimeException ignored) {
            // Keep last-known-good configuration until the next refresh succeeds.
        }
    }

    private void sleepBackoff(int attempt) {
        long jitter = (attempt + 1) * 100L;
        try {
            Thread.sleep(jitter);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private String currentVersionEnvironmentId() {
        return current == null ? sdkKey : current.environmentId();
    }

    private static boolean matches(ConfigSnapshot.RuleSnapshot rule, UserContext user) {
        String actual = user.attributes().get(rule.attribute());
        if (actual == null && ("key".equals(rule.attribute()) || "user.key".equals(rule.attribute()))) {
            actual = user.key();
        }
        return switch (rule.operator().toUpperCase()) {
            case "EQUALS" -> actual != null && actual.equals(rule.value());
            case "NOT_EQUALS" -> actual != null && !actual.equals(rule.value());
            case "IN_LIST" -> actual != null && java.util.Arrays.stream(rule.value() == null ? new String[0] : rule.value().split(","))
                .map(String::trim).anyMatch(actual::equals);
            case "EXISTS" -> actual != null && !actual.isBlank();
            default -> false;
        };
    }

    public static int bucket(String environmentId, String flagKey, String salt, String userKey) {
        String stableTuple = environmentId + "." + flagKey + "." + salt + "." + userKey;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(stableTuple.getBytes(StandardCharsets.UTF_8));
            long value = ((long) (digest[0] & 0xff) << 24)
                | ((long) (digest[1] & 0xff) << 16)
                | ((long) (digest[2] & 0xff) << 8)
                | (digest[3] & 0xff);
            return (int) ((value & 0xffffffffL) % 10000);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
