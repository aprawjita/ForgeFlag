# Benchmarks

Record machine, dataset, duration, p50/p95/p99, throughput and cache hit ratio for every benchmark run.

Required scenarios:

- 10,000 deterministic local Java SDK evaluations
- Warm-cache and cold-cache configuration fetch
- Redis unavailable fallback
- Kafka unavailable and outbox recovery
