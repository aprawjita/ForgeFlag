package com.flagforge.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EvaluationEventService {
    private final EvaluationEventRepository events;
    private final OutboxEventRepository outbox;
    private final ObjectMapper objectMapper;
    private final MeterRegistry metrics;

    public EvaluationEventService(EvaluationEventRepository events, OutboxEventRepository outbox,
                                  ObjectMapper objectMapper, MeterRegistry metrics) {
        this.events = events;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    public record IncomingEvent(UUID eventId, String flagKey, String userKey, String variation,
                                String reason, Instant evaluatedAt) {}
    public record IngestionResult(int accepted, int duplicates) {}
    private record PublishedEvaluation(UUID eventId, UUID environmentId, String flagKey,
                                       String userKey, String variation, String reason,
                                       Instant evaluatedAt) {}

    @Transactional
    public IngestionResult ingest(UUID environmentId, List<IncomingEvent> incoming) {
        int accepted = 0;
        int duplicates = 0;
        Set<UUID> batchIds = new HashSet<>();
        for (IncomingEvent item : incoming) {
            if (!batchIds.add(item.eventId())) {
                duplicates++;
                continue;
            }
            Instant evaluatedAt = item.evaluatedAt() == null ? Instant.now() : item.evaluatedAt();
            int inserted = events.insertIfAbsent(UUID.randomUUID(), item.eventId(), environmentId,
                item.flagKey(), item.userKey(), item.variation(), item.reason(), evaluatedAt);
            if (inserted == 0) {
                duplicates++;
                continue;
            }
            PublishedEvaluation message = new PublishedEvaluation(item.eventId(), environmentId,
                item.flagKey(), item.userKey(), item.variation(), item.reason(), evaluatedAt);
            try {
                outbox.save(new OutboxEvent(environmentId, "EVALUATION_RECORDED",
                    objectMapper.writeValueAsString(message)));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Could not serialize evaluation event", e);
            }
            accepted++;
        }
        if (accepted > 0) metrics.counter("flagforge.evaluation.events", "result", "accepted").increment(accepted);
        if (duplicates > 0) metrics.counter("flagforge.evaluation.events", "result", "duplicate").increment(duplicates);
        return new IngestionResult(accepted, duplicates);
    }
}
