package com.flagforge.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EvaluationEventServiceTest {
    private final EvaluationEventRepository events = mock(EvaluationEventRepository.class);
    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    private final EvaluationEventService service = new EvaluationEventService(
        events, outbox, new ObjectMapper().findAndRegisterModules(), new SimpleMeterRegistry());

    @Test
    void duplicateIdsAreNotStoredOrRepublished() {
        UUID eventId = UUID.randomUUID();
        UUID environmentId = UUID.randomUUID();
        when(events.insertIfAbsent(any(), eq(eventId), eq(environmentId), anyString(), anyString(),
            anyString(), anyString(), any())).thenReturn(0);
        var event = new EvaluationEventService.IncomingEvent(eventId, "checkout", "user-1",
            "on", "DEFAULT", Instant.now());

        EvaluationEventService.IngestionResult result = service.ingest(environmentId, List.of(event, event));

        assertEquals(0, result.accepted());
        assertEquals(2, result.duplicates());
        verify(events).insertIfAbsent(any(), eq(eventId), eq(environmentId), anyString(), anyString(),
            anyString(), anyString(), any());
        verify(outbox, never()).save(any());
    }

    @Test
    void acceptedEvaluationAndOutboxRecordAreCreatedTogether() {
        UUID eventId = UUID.randomUUID();
        UUID environmentId = UUID.randomUUID();
        when(events.insertIfAbsent(any(), eq(eventId), eq(environmentId), anyString(), anyString(),
            anyString(), anyString(), any())).thenReturn(1);
        var event = new EvaluationEventService.IncomingEvent(eventId, "checkout", "user-1",
            "on", "DEFAULT", Instant.now());

        EvaluationEventService.IngestionResult result = service.ingest(environmentId, List.of(event));

        assertEquals(1, result.accepted());
        assertEquals(0, result.duplicates());
        verify(events).insertIfAbsent(any(), eq(eventId), eq(environmentId), anyString(), anyString(),
            anyString(), anyString(), any());
        verify(outbox).save(argThat(item -> item.getAggregateId().equals(environmentId)
            && item.getEventType().equals("EVALUATION_RECORDED")));
    }
}
