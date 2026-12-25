package br.com.gmontinny.infrastructure.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "auth_refresh_token")
class AuthRefreshTokenEntity {

    @Id
    @Column(name = "token_hash", length = 64)
    String tokenHash;
    @Column(name = "user_id", nullable = false, length = 36)
    String userId;
    @Column(name = "expires_at", nullable = false)
    Instant expiresAt;
    @Column(nullable = false)
    boolean revoked;
}
