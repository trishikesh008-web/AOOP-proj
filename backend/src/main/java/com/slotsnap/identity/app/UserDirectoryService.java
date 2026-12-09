package com.slotsnap.identity.app;

import com.slotsnap.identity.api.UserDirectory;
import com.slotsnap.identity.infra.UserEntity;
import com.slotsnap.identity.infra.UserRepository;
import com.slotsnap.shared.domain.UserId;
import com.slotsnap.shared.web.NotFoundException;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Adapter exposing account data through the published {@link UserDirectory} interface. */
@Service
public class UserDirectoryService implements UserDirectory {

  private final UserRepository users;

  public UserDirectoryService(UserRepository users) {
    this.users = users;
  }

  @Override
  public Optional<UserView> find(UserId userId) {
    return users.findById(userId.value()).map(UserDirectoryService::toView);
  }

  @Override
  public UserView require(UserId userId) {
    return find(userId)
        .orElseThrow(
            () -> new NotFoundException("USER_NOT_FOUND", "User " + userId + " not found"));
  }

  private static UserView toView(UserEntity user) {
    return new UserView(
        UserId.of(user.getId()),
        user.getEmail(),
        user.getFullName(),
        user.getTimezone(),
        user.getExpoPushToken(),
        user.isEmailVerified(),
        user.getRole().name());
  }
}
