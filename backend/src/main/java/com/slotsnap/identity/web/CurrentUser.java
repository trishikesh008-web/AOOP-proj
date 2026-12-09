package com.slotsnap.identity.web;

import com.slotsnap.identity.domain.Role;
import java.util.UUID;

/**
 * Authenticated principal resolved from the JWT. {@code memberId} is present for member accounts
 * and {@code null} for admin/trainer-only accounts.
 */
public record CurrentUser(UUID userId, String email, Role role, UUID memberId) {}
