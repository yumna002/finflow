package com.example.finflow.modules.auth.security;

import com.example.finflow.modules.auth.enums.RoleEnum;

public record AuthPrincipal(
    Long userId,
    Long sessionId,
    String jti,
    int tokenVersion,
    RoleEnum role
) {
}
