package com.dat.dateca.infra.security;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import java.time.Instant;
import java.util.Optional;

interface SecurityTokenRepository extends JpaRepository<SecurityToken, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SecurityToken> findByDigestAndPurpose(String digest, String purpose);

    @Modifying
    @Query("delete from SecurityToken t where t.expiresAt <= :now")
    void purge(Instant now);
}
