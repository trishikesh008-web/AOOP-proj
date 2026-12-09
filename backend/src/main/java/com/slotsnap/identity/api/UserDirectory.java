package com.slotsnap.identity.api;

import com.slotsnap.shared.domain.UserId;
import java.util.Optional;

/** Published lookup for platform accounts used by the four business contexts. */
public interface UserDirectory {

  Optional<UserView> find(UserId userId);

  UserView require(UserId userId);

  /** Read-only account view; never exposes the password hash. */
  record UserView(
      UserId id,
      String email,
      String fullName,
      String timezone,
      String pushToken,
      boolean emailVerified,
      String role) {}
}
