# ADR 001: Modular Monolith

## Decision

Start FlagForge as a modular monolith rather than distributed microservices.

## Rationale

It minimizes operational complexity while preserving module boundaries for future extraction. PostgreSQL, Redis and Kafka solve concrete data, cache and event needs without premature service splitting.
