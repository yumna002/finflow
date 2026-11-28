package com.example.finflow.modules.auth;

import com.example.finflow.modules.auth.dto.request.LoginRequest;
import com.example.finflow.modules.auth.dto.request.RefreshTokenRequest;
import com.example.finflow.modules.auth.dto.request.RegisterRequest;
import com.example.finflow.modules.auth.dto.response.AuthResponse;
import com.example.finflow.modules.auth.dto.response.RefreshTokenResponse;
import com.example.finflow.modules.auth.entity.AuthSession;
import com.example.finflow.modules.auth.entity.BlockedAccessToken;
import com.example.finflow.modules.auth.entity.RefreshToken;
import com.example.finflow.modules.auth.entity.User;
import com.example.finflow.modules.auth.enums.RoleEnum;
import com.example.finflow.modules.auth.repository.AuthSessionRepository;
import com.example.finflow.modules.auth.repository.BlockedAccessTokenRepository;
import com.example.finflow.modules.auth.repository.RefreshTokenRepository;
import com.example.finflow.modules.auth.repository.UserRepository;
import com.example.finflow.modules.auth.security.AuthPrincipal;
import com.example.finflow.modules.auth.utils.GeneratedTokens;
import com.example.finflow.modules.auth.utils.JwtTokenService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final AuthSessionRepository authSessionRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final BlockedAccessTokenRepository blockedAccessTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthService(
        UserRepository userRepository,
        AuthSessionRepository authSessionRepository,
        RefreshTokenRepository refreshTokenRepository,
        BlockedAccessTokenRepository blockedAccessTokenRepository,
        PasswordEncoder passwordEncoder,
        JwtTokenService jwtTokenService
    ) {
        this.userRepository = userRepository;
        this.authSessionRepository = authSessionRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.blockedAccessTokenRepository = blockedAccessTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public void register(RegisterRequest request) {
        String username = normalizeUsername(request.username());
        if (userRepository.existsByUsername(username)) {
            throw new AuthException(HttpStatus.CONFLICT, "Username is already taken");
        }

        User user = new User(username, passwordEncoder.encode(request.password()), RoleEnum.USER);
        userRepository.save(user);
    }

    @Transactional
    public AuthResponse adminLogin(LoginRequest request) {
        return login(request, RoleEnum.ADMIN);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        return login(request, RoleEnum.USER);
    }

    @Transactional
    public void logout(AuthPrincipal principal) {
        User user = findUser(principal.userId());
        AuthSession session = findSession(principal.sessionId(), user.getId());

        session.revoke();
        refreshTokenRepository.findByAuthSession_Id(session.getId())
            .ifPresent(RefreshToken::revoke);
        blockedAccessTokenRepository.save(new BlockedAccessToken(principal.jti()));
    }

    @Transactional
    public void logoutAll(AuthPrincipal principal) {
        User user = findUser(principal.userId());
        List<AuthSession> sessions = authSessionRepository.findAllByUserIdForUpdate(user.getId());

        for (AuthSession session : sessions) {
            session.revoke();
            refreshTokenRepository.findByAuthSession_Id(session.getId())
                .ifPresent(RefreshToken::revoke);
        }

        user.incrementTokenVersion();
        blockedAccessTokenRepository.save(new BlockedAccessToken(principal.jti()));
    }

    @Transactional
    public RefreshTokenResponse updateRefreshToken(
        AuthPrincipal principal,
        RefreshTokenRequest request
    ) {
        User user = findUser(principal.userId());
        AuthSession session = findSession(principal.sessionId(), user.getId());
        RefreshToken storedToken = refreshTokenRepository.findByAuthSessionIdForUpdate(session.getId())
            .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));

        String presentedHash = DigestUtils.sha256Hex(request.refreshToken());
        boolean matches = MessageDigest.isEqual(
            storedToken.getTokenHash().getBytes(StandardCharsets.US_ASCII),
            presentedHash.getBytes(StandardCharsets.US_ASCII)
        );
        if (storedToken.isRevoked() || !matches) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
        }

        String newRefreshToken = jwtTokenService.generateRefreshToken();
        storedToken.rotate(DigestUtils.sha256Hex(newRefreshToken));
        return new RefreshTokenResponse(newRefreshToken);
    }

    private AuthResponse login(LoginRequest request, RoleEnum requiredRole) {
        String username = normalizeUsername(request.username());
        User user = userRepository.findByUsername(username)
            .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        if (user.getRole() != requiredRole) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Account is not permitted to use this login");
        }

        AuthSession session = authSessionRepository.save(new AuthSession(user));
        GeneratedTokens tokens = jwtTokenService.generateTokens(user, session);
        refreshTokenRepository.save(
            new RefreshToken(session, DigestUtils.sha256Hex(tokens.refreshToken()))
        );
        return new AuthResponse(tokens.accessToken(), tokens.refreshToken());
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private AuthSession findSession(Long sessionId, Long userId) {
        return authSessionRepository.findByIdAndUser_Id(sessionId, userId)
            .filter(session -> !session.isRevoked())
            .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Session is not active"));
    }

    private String normalizeUsername(String username) {
        return username.strip().toLowerCase(Locale.ROOT);
    }
}
