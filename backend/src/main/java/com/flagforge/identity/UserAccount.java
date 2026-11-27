package com.flagforge.identity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class UserAccount {
    @Id
    private UUID id;
    @Column(nullable=false, unique=true)
    private String email;
    @Column(name="password_hash", nullable=false)
    private String passwordHash;
    @Column(nullable=false)
    private String status = "ACTIVE";
    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();

    protected UserAccount() {}
    public UserAccount(String email, String passwordHash) {
        id = UUID.randomUUID();
        this.email = email;
        this.passwordHash = passwordHash;
    }
    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getStatus() { return status; }
}
