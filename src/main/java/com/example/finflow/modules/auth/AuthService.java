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

    //stores the repositories and security dependencies used by authentication operations
    private final UserRepository userRepository;
    private final AuthSessionRepository authSessionRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final BlockedAccessTokenRepository blockedAccessTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    //receives authentication dependencies through dependency injection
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

    //registers a standard user account
    @Transactional
    public void register(RegisterRequest request) {
        //normalizes the username before checking availability
        String username = normalizeUsername(request.username());
        if (userRepository.existsByUsername(username)) {
            throw new AuthException(HttpStatus.CONFLICT, "Username is already taken");
        }

        //creates and saves the user with an encoded password and standard role
        User user = new User(username, passwordEncoder.encode(request.password()), RoleEnum.USER);
        userRepository.save(user);
    }

    //starts an admin login flow that requires an administrator account
    @Transactional
    public AuthResponse adminLogin(LoginRequest request) {
        return login(request, RoleEnum.ADMIN);
    }

    //starts a standard user login flow
    @Transactional
    public AuthResponse login(LoginRequest request) {
        return login(request, RoleEnum.USER);
    }

    //logs out the authenticated session only
    @Transactional
    public void logout(AuthPrincipal principal) {
        //loads the user and verifies that the presented session belongs to that user
        User user = findUser(principal.userId());
        AuthSession session = findSession(principal.sessionId(), user.getId());

        //revokes the session and its refresh token, then blocks the current access token
        session.revoke();
        refreshTokenRepository.findByAuthSession_Id(session.getId())
            .ifPresent(RefreshToken::revoke);
        blockedAccessTokenRepository.save(new BlockedAccessToken(principal.jti()));
    }

    //logs out every active session belonging to the authenticated user
    @Transactional
    public void logoutAll(AuthPrincipal principal) {
        //locks and loads all sessions owned by the user
        User user = findUser(principal.userId());
        List<AuthSession> sessions = authSessionRepository.findAllByUserIdForUpdate(user.getId());

        //revokes each session and any refresh token associated with it
        for (AuthSession session : sessions) {
            session.revoke();
            refreshTokenRepository.findByAuthSession_Id(session.getId())
                .ifPresent(RefreshToken::revoke);
        }

        //invalidates existing access tokens and blocks the token used for this request
        user.incrementTokenVersion();
        blockedAccessTokenRepository.save(new BlockedAccessToken(principal.jti()));
    }

    //validates the refresh token and rotates it for the same authenticated session
    @Transactional
    public RefreshTokenResponse updateRefreshToken(
        AuthPrincipal principal,
        RefreshTokenRequest request
    ) {
        //loads and verifies the user and active authentication session
        User user = findUser(principal.userId());
        AuthSession session = findSession(principal.sessionId(), user.getId());

        //locks and loads the refresh token associated with the session
        RefreshToken storedToken = refreshTokenRepository.findByAuthSessionIdForUpdate(session.getId())
            .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));

        //compares the presented token with the stored hash using constant-time comparison
        String presentedHash = DigestUtils.sha256Hex(request.refreshToken());
        boolean matches = MessageDigest.isEqual(
            storedToken.getTokenHash().getBytes(StandardCharsets.US_ASCII),
            presentedHash.getBytes(StandardCharsets.US_ASCII)
        );

        //rejects rotated or revoked refresh tokens
        if (storedToken.isRevoked() || !matches) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
        }

        //generates and stores a replacement refresh-token hash
        String newRefreshToken = jwtTokenService.generateRefreshToken();
        storedToken.rotate(DigestUtils.sha256Hex(newRefreshToken));
        return new RefreshTokenResponse(newRefreshToken);
    }

    //authenticates a username and password and creates an access/refresh token pair
    private AuthResponse login(LoginRequest request, RoleEnum requiredRole) {
        //normalizes the username and loads the account
        String username = normalizeUsername(request.username());
        User user = userRepository.findByUsername(username)
            .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));

        //verifies the password and ensures the account has the required role
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        if (user.getRole() != requiredRole) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Account is not permitted to use this login");
        }

        //creates a new session and generates access and refresh tokens
        AuthSession session = authSessionRepository.save(new AuthSession(user));
        GeneratedTokens tokens = jwtTokenService.generateTokens(user, session);

        //stores only the refresh-token hash for later verification
        refreshTokenRepository.save(
            new RefreshToken(session, DigestUtils.sha256Hex(tokens.refreshToken()))
        );
        return new AuthResponse(tokens.accessToken(), tokens.refreshToken());
    }

    //loads a user or throws a not-found authentication service error
    private User findUser(Long userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "User not found"));
    }

    //loads an active session that belongs to the requested user
    private AuthSession findSession(Long sessionId, Long userId) {
        return authSessionRepository.findByIdAndUser_Id(sessionId, userId)
            .filter(session -> !session.isRevoked())
            .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Session is not active"));
    }

    //normalizes usernames consistently during registration and login
    private String normalizeUsername(String username) {
        return username.strip().toLowerCase(Locale.ROOT);
    }
}
