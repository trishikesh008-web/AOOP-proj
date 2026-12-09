package com.slotsnap.identity.app;

/** Access + refresh token returned by login and refresh. */
public record TokenPair(String accessToken, String refreshToken, long accessExpiresInSeconds) {}
