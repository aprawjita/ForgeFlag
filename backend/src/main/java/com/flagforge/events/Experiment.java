package com.flagforge.events;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "experiments")
public class Experiment {
    @Id private UUID id;
    @Column(name="flag_id", nullable=false) private UUID flagId;
    @Column private String hypothesis;
    @Column(nullable=false) private String status="DRAFT";
    @Column(name="primary_metric",nullable=false) private String primaryMetric;
    @Column(name="start_at") private Instant startAt;
    @Column(name="end_at") private Instant endAt;
    @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
    protected Experiment(){}
    public Experiment(UUID flagId,String hypothesis,String primaryMetric){
        id=UUID.randomUUID();this.flagId=flagId;this.hypothesis=hypothesis;this.primaryMetric=primaryMetric;
    }
    public UUID getId(){return id;} public UUID getFlagId(){return flagId;} public String getHypothesis(){return hypothesis;} public String getStatus(){return status;} public String getPrimaryMetric(){return primaryMetric;} public Instant getStartAt(){return startAt;} public Instant getEndAt(){return endAt;}
    public void start(){status="RUNNING";startAt=Instant.now();}
    public void stop(){status="STOPPED";endAt=Instant.now();}
}
