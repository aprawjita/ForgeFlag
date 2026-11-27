package com.flagforge.tenant;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="projects", uniqueConstraints=@UniqueConstraint(columnNames={"organization_id","key"}))
public class Project {
    @Id private UUID id;
    @Column(name="organization_id", nullable=false) private UUID organizationId;
    @Column(nullable=false) private String name;
    @Column(name="key", nullable=false) private String key;
    @Column(name="created_at", nullable=false) private Instant createdAt=Instant.now();
    protected Project(){}
    public Project(UUID organizationId,String name,String key){id=UUID.randomUUID();this.organizationId=organizationId;this.name=name;this.key=key;}
    public UUID getId(){return id;} public UUID getOrganizationId(){return organizationId;} public String getName(){return name;} public String getKey(){return key;}
}
