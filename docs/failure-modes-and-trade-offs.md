# Failure Modes and Trade-offs

- **PostgreSQL unavailable:** Management writes fail; SDK instances retain the last-known-good snapshot.
- **Redis unavailable:** Configuration reads fall back to PostgreSQL; cache-aside protection remains part of the implementation.
- **Kafka unavailable:** Committed outbox rows remain durable and publish after recovery; ingestion remains retryable.
- **Stale SDK configuration:** The SDK rejects lower versions and reports config age/version.
- **Flag evaluation:** Feature flags never replace authorization decisions.
- **Concurrent updates:** `@Version` checks reject lost updates with HTTP 409.
