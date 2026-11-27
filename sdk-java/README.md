# FlagForge Java SDK

## Usage

```java
FlagForgeClient client = FlagForgeClient.initialize(
    sdkKey,
    "http://localhost:8080",
    FlagForgeOptions.defaults()
);

UserContext user = new UserContext(
    "user-1024",
    Map.of("country", "IN", "plan", "pro")
);

EvaluationResult result = client.evaluate("new-checkout", user);
boolean enabled = client.isEnabled("new-checkout", user);

client.close();
```

The SDK bootstraps configuration over HTTP, evaluates decisions locally, periodically refreshes, rejects older versions, and retains the last known-good snapshot when refresh fails.
