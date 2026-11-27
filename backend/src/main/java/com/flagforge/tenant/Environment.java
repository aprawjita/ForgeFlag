package com.flagforge.tenant;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="environments", uniqueConstraints=@UniqueConstraint(columnNames={"project_id","key"}))
public class Environment {
    @Id private UUID id;
    @Column(name="project_id", nullable=false) private UUID projectId;
    @Column(nullable=false) private String name;
    @Column(name="key", nullable=false) private String key;
    @Column(name="sdk_key_hash", nullable=false, unique=true) private String sdkKeyHash;
    @Column(name="config_version", nullable=false) private long configVersion=1;
    @Column(name="created_at", nullable=false) private Instant createdAt=Instant.now();
    protected Environment(){}
    public Environment(UUID projectId,String name,String key,String sdkKeyHash){id=UUID.randomUUID();this.projectId=projectId;this.name=name;this.key=key;this.sdkKeyHash=sdkKeyHash;}
    public UUID getId(){return id;} public UUID getProjectId(){return projectId;} public String getName(){return name;} public String getKey(){return key;} public String getSdkKeyHash(){return sdkKeyHash;} public long getConfigVersion(){return configVersion;}
    public void bumpConfigVersion(){configVersion++;}
}
