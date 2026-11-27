package com.flagforge.audit;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="audit_logs")
public class AuditLog {
    @Id private UUID id;
    @Column(name="organization_id",nullable=false) private UUID organizationId;
    @Column(name="actor_id") private UUID actorId;
    @Column(nullable=false) private String action;
    @Column(name="resource_type",nullable=false) private String resourceType;
    @Column(name="resource_id",nullable=false) private UUID resourceId;
    @Column(name="before_summary") private String beforeSummary;
    @Column(name="after_summary") private String afterSummary;
    @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
    protected AuditLog(){}
    public AuditLog(UUID organizationId,UUID actorId,String action,String resourceType,UUID resourceId,String before,String after){id=UUID.randomUUID();this.organizationId=organizationId;this.actorId=actorId;this.action=action;this.resourceType=resourceType;this.resourceId=resourceId;this.beforeSummary=before;this.afterSummary=after;}
    public UUID getId(){return id;} public UUID getOrganizationId(){return organizationId;} public UUID getActorId(){return actorId;} public String getAction(){return action;} public String getResourceType(){return resourceType;} public UUID getResourceId(){return resourceId;} public String getBeforeSummary(){return beforeSummary;} public String getAfterSummary(){return afterSummary;} public Instant getCreatedAt(){return createdAt;}
}
