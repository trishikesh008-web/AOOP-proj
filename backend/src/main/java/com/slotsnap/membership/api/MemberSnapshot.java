package com.slotsnap.membership.api;

import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.UserId;

/** Read-only view of a member published to other contexts. */
public record MemberSnapshot(
    MemberId id,
    UserId userId,
    String fullName,
    String email,
    String phone,
    boolean emailOptIn,
    boolean pushOptIn,
    String timezone,
    String pushToken) {}
