package com.flagforge.flags;
import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name="targeting_rules", uniqueConstraints=@UniqueConstraint(columnNames={"flag_id","priority"}))
public class TargetingRule {
    @Id private UUID id;
    @Column(name="flag_id",nullable=false) private UUID flagId;
    @Column(nullable=false) private int priority;
    @Column(nullable=false) private String attribute;
    @Column(nullable=false) private String operator;
    @Column private String value;
    @Column(name="serve_variation",nullable=false) private String serveVariation;
    protected TargetingRule(){}
    public TargetingRule(UUID flagId,int priority,String attribute,String operator,String value,String serveVariation){id=UUID.randomUUID();this.flagId=flagId;this.priority=priority;this.attribute=attribute;this.operator=operator;this.value=value;this.serveVariation=serveVariation;}
    public UUID getId(){return id;} public UUID getFlagId(){return flagId;} public int getPriority(){return priority;} public String getAttribute(){return attribute;} public String getOperator(){return operator;} public String getValue(){return value;} public String getServeVariation(){return serveVariation;}
}
