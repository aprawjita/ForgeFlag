package com.flagforge.flags;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="feature_flags", uniqueConstraints=@UniqueConstraint(columnNames={"environment_id","key"}))
public class FeatureFlag {
    @Id private UUID id;
    @Column(name="environment_id", nullable=false) private UUID environmentId;
    @Column(name="key", nullable=false) private String key;
    @Column(nullable=false) private String name;
    @Column private String description;
    @Column(nullable=false) private boolean enabled=true;
    @Column(nullable=false) private boolean archived=false;
    @Column(name="default_variation", nullable=false) private String defaultVariation="off";
    @Column(nullable=false) private int percentage=0;
    @Column(name="rollout_salt", nullable=false) private String rolloutSalt;
    @Version @Column(nullable=false) private long version=1;
    @Column(name="updated_at", nullable=false) private Instant updatedAt=Instant.now();
    protected FeatureFlag(){}
    public FeatureFlag(UUID environmentId,String key,String name,String description){id=UUID.randomUUID();this.environmentId=environmentId;this.key=key;this.name=name;this.description=description;this.rolloutSalt=id.toString();}
    public UUID getId(){return id;} public UUID getEnvironmentId(){return environmentId;} public String getKey(){return key;} public String getName(){return name;} public String getDescription(){return description;} public boolean isEnabled(){return enabled;} public boolean isArchived(){return archived;} public String getDefaultVariation(){return defaultVariation;} public int getPercentage(){return percentage;} public String getRolloutSalt(){return rolloutSalt;} public long getVersion(){return version;}
    public void update(String name,String description,Boolean enabled,Boolean archived,String defaultVariation,Integer percentage,String rolloutSalt){
        if(name!=null)this.name=name;if(description!=null)this.description=description;if(enabled!=null)this.enabled=enabled;if(archived!=null)this.archived=archived;if(defaultVariation!=null)this.defaultVariation=defaultVariation;if(percentage!=null)this.percentage=percentage;if(rolloutSalt!=null)this.rolloutSalt=rolloutSalt;this.updatedAt=Instant.now();
    }
}
