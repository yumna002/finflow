package com.example.finflow.modules.auth.repository;

import com.example.finflow.modules.auth.entity.BlockedAccessToken;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BlockedAccessTokenRepository extends JpaRepository<BlockedAccessToken, Long> {
    boolean existsByJti(String jti);
}
