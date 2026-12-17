package com.dat.dateca.infra.security;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "security_token", indexes = @Index(name = "idx_security_expiry", columnList = "expires_at"))
@Getter
@NoArgsConstructor
@AllArgsConstructor
class SecurityToken {
    @Id @Column(length = 64)
    private String digest;
    @Column(nullable = false)
    private Long userId;
    @Column(nullable = false, length = 16)
    private String purpose;
    @Column(nullable = false, length = 64)
    private String versionHash;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
}
