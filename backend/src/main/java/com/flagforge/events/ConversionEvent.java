package com.flagforge.events;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="conversion_events")
public class ConversionEvent {
    @Id private UUID id;
    @Column(name="event_id",nullable=false,unique=true) private UUID eventId;
    @Column(name="experiment_id",nullable=false) private UUID experimentId;
    @Column(name="subject_key_hash",nullable=false) private String subjectKeyHash;
    @Column(name="metric_key",nullable=false) private String metricKey;
    @Column(nullable=false) private BigDecimal value;
    @Column(nullable=false) private Instant timestamp;
    protected ConversionEvent(){}
    public ConversionEvent(UUID eventId,UUID experimentId,String subjectKeyHash,String metricKey,BigDecimal value,Instant timestamp){
        id=UUID.randomUUID();this.eventId=eventId;this.experimentId=experimentId;this.subjectKeyHash=subjectKeyHash;this.metricKey=metricKey;this.value=value;this.timestamp=timestamp;
    }
    public UUID getId(){return id;} public UUID getEventId(){return eventId;} public UUID getExperimentId(){return experimentId;} public String getSubjectKeyHash(){return subjectKeyHash;} public String getMetricKey(){return metricKey;} public BigDecimal getValue(){return value;} public Instant getTimestamp(){return timestamp;}
}
