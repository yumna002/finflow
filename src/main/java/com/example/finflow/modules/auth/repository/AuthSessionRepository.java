package com.example.finflow.modules.auth.repository;

import com.example.finflow.modules.auth.entity.AuthSession;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface AuthSessionRepository extends JpaRepository<AuthSession, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AuthSession> findByIdAndUser_Id(Long id, Long userId);

    @Query("select session from AuthSession session where session.id = :id and session.user.id = :userId")
    Optional<AuthSession> findByIdAndUserIdForAuthentication(
        @Param("id") Long id,
        @Param("userId") Long userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AuthSession session where session.user.id = :userId")
    List<AuthSession> findAllByUserIdForUpdate(@Param("userId") Long userId);
}
