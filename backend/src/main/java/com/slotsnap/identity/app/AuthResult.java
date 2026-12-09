package com.slotsnap.identity.app;

import java.util.UUID;

/** Result of a successful register/login/refresh. */
public record AuthResult(
    String accessToken,
    String refreshToken,
    long expiresIn,
    UUID userId,
    UUID memberId,
    String email,
    String fullName,
    String role,
    boolean emailVerified,
    String verificationToken) {}
