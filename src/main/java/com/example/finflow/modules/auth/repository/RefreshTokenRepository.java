package com.example.finflow.modules.auth.repository;

import com.example.finflow.modules.auth.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByAuthSession_Id(Long authSessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select token from RefreshToken token where token.authSession.id = :authSessionId")
    Optional<RefreshToken> findByAuthSessionIdForUpdate(@Param("authSessionId") Long authSessionId);
}
