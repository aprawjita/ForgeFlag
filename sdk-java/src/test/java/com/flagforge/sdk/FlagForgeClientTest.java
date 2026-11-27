package com.flagforge.sdk;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FlagForgeClientTest {
    @Test
    void stableBucketIsRepeatable() {
        int first = FlagForgeClient.bucket("env-1", "checkout", "salt", "user-1");
        int second = FlagForgeClient.bucket("env-1", "checkout", "salt", "user-1");
        assertEquals(first, second);
        assertTrue(first >= 0 && first < 10_000);
    }

    @Test
    void bootstrapsAndEvaluatesLocallyWithoutNetworkPerDecision() throws Exception {
        String json = """
            {"environmentId":"env-1","version":7,"flags":[{
              "key":"checkout","name":"Checkout","enabled":true,"archived":false,
              "defaultVariation":"off","percentage":0,"rolloutSalt":"salt","version":7,
              "rules":[{"id":"rule-1","priority":1,"attribute":"country","operator":"EQUALS","value":"IN","serveVariation":"on"}]
            }]}
            """;
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/v1/sdk/config", exchange -> {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try (FlagForgeClient client = FlagForgeClient.initialize(
            "test-sdk-key",
            "http://localhost:" + server.getAddress().getPort(),
            FlagForgeOptions.defaults()
        )) {
            EvaluationResult result = client.evaluate(
                "checkout",
                new UserContext("user-1", java.util.Map.of("country", "IN"))
            );
            assertTrue(result.enabled());
            assertEquals("RULE_MATCH", result.reason());
            assertEquals(7, result.configVersion());
            assertEquals("rule-1", result.ruleId());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsOlderRefreshedConfiguration() throws Exception {
        String json = """
            {"environmentId":"env-1","version":5,"flags":[]}
            """;
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/v1/sdk/config", exchange -> {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try (FlagForgeClient client = FlagForgeClient.initialize(
            "test-sdk-key",
            "http://localhost:" + server.getAddress().getPort()
        )) {
            assertEquals(5, client.getConfigVersion());
            client.refresh();
            assertEquals(5, client.getConfigVersion());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void percentageRolloutKeepsUsersOutsideTheBucketDisabled() throws Exception {
        String json = """
            {"environmentId":"env-1","version":5,"flags":[{
              "key":"checkout","name":"Checkout","enabled":true,"archived":false,
              "defaultVariation":"on","percentage":1,"rolloutSalt":"salt","version":5,"rules":[]
            }]}
            """;
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/v1/sdk/config", exchange -> {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try (FlagForgeClient client = FlagForgeClient.initialize(
            "test-sdk-key",
            "http://localhost:" + server.getAddress().getPort()
        )) {
            String userKey = "outside-1-percent";
            while (FlagForgeClient.bucket("env-1", "checkout", "salt", userKey) < 100) {
                userKey += "-next";
            }
            EvaluationResult result = client.evaluate("checkout", UserContext.of(userKey));
            assertFalse(result.enabled());
            assertEquals("off", result.value());
            assertEquals("PERCENTAGE_NOT_SELECTED", result.reason());
        } finally {
            server.stop(0);
        }
    }
}
