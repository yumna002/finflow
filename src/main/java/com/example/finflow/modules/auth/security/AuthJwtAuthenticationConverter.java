package com.example.finflow.modules.auth.security;

import com.example.finflow.modules.auth.entity.AuthSession;
import com.example.finflow.modules.auth.entity.User;
import com.example.finflow.modules.auth.enums.RoleEnum;
import com.example.finflow.modules.auth.repository.AuthSessionRepository;
import com.example.finflow.modules.auth.repository.BlockedAccessTokenRepository;
import com.example.finflow.modules.auth.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class AuthJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository userRepository;
    private final AuthSessionRepository authSessionRepository;
    private final BlockedAccessTokenRepository blockedAccessTokenRepository;

    public AuthJwtAuthenticationConverter(
        UserRepository userRepository,
        AuthSessionRepository authSessionRepository,
        BlockedAccessTokenRepository blockedAccessTokenRepository
    ) {
        this.userRepository = userRepository;
        this.authSessionRepository = authSessionRepository;
        this.blockedAccessTokenRepository = blockedAccessTokenRepository;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Long userId = parseId(jwt.getClaimAsString("userId"));
        Long sessionId = parseId(jwt.getClaimAsString("sessionId"));
        String jti = jwt.getId();
        Object versionClaim = jwt.getClaim("userTokenVersion");
        if (!(versionClaim instanceof Number version)) {
            throw new BadCredentialsException("Invalid access token");
        }
        int tokenVersion = version.intValue();
        String roleClaim = jwt.getClaimAsString("userRole");
        RoleEnum role = parseRole(roleClaim);

        User user = userRepository.findById(userId)
            .orElseThrow(() -> new BadCredentialsException("Invalid access token"));
        Optional<AuthSession> session =
            authSessionRepository.findByIdAndUserIdForAuthentication(sessionId, userId);

        if (session.isEmpty()
            || session.get().isRevoked()
            || user.getTokenVersion() != tokenVersion
            || user.getRole() != role
            || jti == null
            || blockedAccessTokenRepository.existsByJti(jti)) {
            throw new BadCredentialsException("Invalid access token");
        }

        AuthPrincipal principal = new AuthPrincipal(userId, sessionId, jti, tokenVersion, role);
        return UsernamePasswordAuthenticationToken.authenticated(
            principal,
            null,
            List.of(new SimpleGrantedAuthority(role.authority()))
        );
    }

    private Long parseId(String value) {
        if (value == null) {
            throw new BadCredentialsException("Invalid access token");
        }
        return Long.valueOf(value);
    }

    private RoleEnum parseRole(String role) {
        for (RoleEnum roleEnum : RoleEnum.values()) {
            if (roleEnum.authority().equals(role)) {
                return roleEnum;
            }
        }
        throw new BadCredentialsException("Invalid access token");
    }
}
