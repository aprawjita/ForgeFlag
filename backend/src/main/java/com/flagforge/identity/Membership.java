package com.flagforge.identity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "memberships", uniqueConstraints=@UniqueConstraint(columnNames={"organization_id","user_id"}))
public class Membership {
    @Id
    private UUID id;
    @Column(name="organization_id", nullable=false)
    private UUID organizationId;
    @Column(name="user_id", nullable=false)
    private UUID userId;
    @Enumerated(EnumType.STRING)
    @Column(nullable=false)
    private Role role;

    protected Membership() {}
    public Membership(UUID organizationId, UUID userId, Role role) {
        this.id = UUID.randomUUID();
        this.organizationId = organizationId;
        this.userId = userId;
        this.role = role;
    }
    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public UUID getUserId() { return userId; }
    public Role getRole() { return role; }
}
