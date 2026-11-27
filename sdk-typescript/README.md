# FlagForge TypeScript SDK

Typed Node.js SDK with deterministic local evaluation and periodic SDK config refresh.

```ts
import { FlagForgeClient } from "@flagforge/sdk";

const client = await FlagForgeClient.initialize("environment-sdk-key", {
  baseUrl: "http://localhost:8080",
});

const result = client.evaluate("checkout", {
  key: "user-1024",
  attributes: { country: "IN", plan: "pro" },
});
console.log(result.enabled, result.reason);

client.close();
```

`initialize` loads `/api/v1/sdk/config` using the `X-SDK-Key` header and refreshes
the snapshot periodically. Failed refreshes and stale server snapshots do not
replace a newer last-known-good configuration. Evaluation stays local between
refreshes. Call `close()` to stop the refresh timer.
