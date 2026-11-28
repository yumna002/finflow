package com.example.finflow.modules.auth;

import com.example.finflow.common.response.ApiResponse;
import com.example.finflow.modules.auth.dto.request.LoginRequest;
import com.example.finflow.modules.auth.dto.request.RefreshTokenRequest;
import com.example.finflow.modules.auth.dto.request.RegisterRequest;
import com.example.finflow.modules.auth.dto.response.AuthResponse;
import com.example.finflow.modules.auth.dto.response.RefreshTokenResponse;
import com.example.finflow.modules.auth.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ApiResponse<Void> register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return ApiResponse.success(HttpStatus.CREATED.value(), "Registration successful", null);
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success(
            HttpStatus.OK.value(),
            "Login successful",
            authService.login(request)
        );
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = "bearerAuth")
    public ApiResponse<Void> logout(@AuthenticationPrincipal AuthPrincipal principal) {
        System.out.println("hello from logout");
        authService.logout(principal);
        return ApiResponse.success(HttpStatus.OK.value(), "Logout successful", null);
    }

    @PostMapping("/logout-all")
    @SecurityRequirement(name = "bearerAuth")
    public ApiResponse<Void> logoutAll(@AuthenticationPrincipal AuthPrincipal principal) {
        authService.logoutAll(principal);
        return ApiResponse.success(HttpStatus.OK.value(), "All sessions logged out", null);
    }

    @PostMapping("/refresh-token")
    @SecurityRequirement(name = "bearerAuth")
    public ApiResponse<RefreshTokenResponse> updateRefreshToken(
        @AuthenticationPrincipal AuthPrincipal principal,
        @Valid @RequestBody RefreshTokenRequest request
    ) {
        return ApiResponse.success(
            HttpStatus.OK.value(),
            "Refresh token updated",
            authService.updateRefreshToken(principal, request)
        );
    }
}
