# ADR 002: PostgreSQL as Authority

## Decision

PostgreSQL is authoritative. Redis accelerates reads and is disposable. Kafka transports durable outbox events.

## Rationale

This separates source of truth, cache and event transport responsibilities and makes recovery behavior explicit.
