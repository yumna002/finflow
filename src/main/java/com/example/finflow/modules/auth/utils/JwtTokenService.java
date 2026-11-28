package com.example.finflow.modules.auth.utils;

import com.example.finflow.modules.auth.entity.AuthSession;
import com.example.finflow.modules.auth.entity.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;
import java.security.SecureRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final JwtEncoder jwtEncoder;
    private final long accessTokenMinutes;

    public JwtTokenService(
        JwtEncoder jwtEncoder,
        @Value("${auth.jwt.access-token-minutes:15}") long accessTokenMinutes
    ) {
        if (accessTokenMinutes <= 0) {
            throw new IllegalArgumentException("Access token lifetime must be positive");
        }
        this.jwtEncoder = jwtEncoder;
        this.accessTokenMinutes = accessTokenMinutes;
    }

    public GeneratedTokens generateTokens(User user, AuthSession session) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer("finflow")
            .issuedAt(now)
            .expiresAt(now.plus(accessTokenMinutes, ChronoUnit.MINUTES))
            .subject(user.getId().toString())
            .id(UUID.randomUUID().toString())
            .claim("userId", user.getId().toString())
            .claim("userRole", user.getRole().authority())
            .claim("sessionId", session.getId().toString())
            .claim("userTokenVersion", user.getTokenVersion())
            .build();

        String accessToken = jwtEncoder.encode(
            JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                claims
            )
        ).getTokenValue();

        return new GeneratedTokens(accessToken, generateRefreshToken());
    }

    public String generateRefreshToken() {
        byte[] refreshBytes = new byte[32];
        SECURE_RANDOM.nextBytes(refreshBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(refreshBytes);
    }
}
