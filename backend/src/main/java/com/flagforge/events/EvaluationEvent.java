package com.flagforge.events;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "evaluation_events", uniqueConstraints = @UniqueConstraint(columnNames = "event_id"))
public class EvaluationEvent {
    @Id
    private UUID id;
    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;
    @Column(name = "environment_id", nullable = false)
    private UUID environmentId;
    @Column(name = "flag_key", nullable = false, length = 100)
    private String flagKey;
    @Column(name = "user_key", nullable = false, length = 255)
    private String userKey;
    @Column(nullable = false, length = 100)
    private String variation;
    @Column(nullable = false, length = 100)
    private String reason;
    @Column(name = "evaluated_at", nullable = false)
    private Instant evaluatedAt;
    @Column(name = "received_at", nullable = false)
    private Instant receivedAt = Instant.now();

    protected EvaluationEvent() {}

    public EvaluationEvent(UUID eventId, UUID environmentId, String flagKey, String userKey,
                          String variation, String reason, Instant evaluatedAt) {
        this.id = UUID.randomUUID();
        this.eventId = eventId;
        this.environmentId = environmentId;
        this.flagKey = flagKey;
        this.userKey = userKey;
        this.variation = variation;
        this.reason = reason;
        this.evaluatedAt = evaluatedAt == null ? Instant.now() : evaluatedAt;
    }

    public UUID getId() { return id; }
    public UUID getEventId() { return eventId; }
    public UUID getEnvironmentId() { return environmentId; }
    public String getFlagKey() { return flagKey; }
    public String getUserKey() { return userKey; }
    public String getVariation() { return variation; }
    public String getReason() { return reason; }
    public Instant getEvaluatedAt() { return evaluatedAt; }
}
