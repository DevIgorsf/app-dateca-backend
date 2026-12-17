package com.dat.dateca.infra.security;

import jakarta.persistence.*;

@Entity
@Table(name = "security_attempt", indexes = @Index(name = "idx_attempt_expiry", columnList = "expires_at"))
class SecurityAttempt {
    @Id @Column(length = 128)
    private String bucket;
    private int attempts;
    @Column(name = "expires_at")
    private long expiresAt;
}
