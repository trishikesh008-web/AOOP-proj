package com.slotsnap.identity.app;

import java.time.Instant;

/** Raised when an account is temporarily locked after repeated failed logins (HTTP 423). */
public class AccountLockedException extends RuntimeException {

  private final Instant lockedUntil;

  public AccountLockedException(Instant lockedUntil) {
    super("Account locked until " + lockedUntil);
    this.lockedUntil = lockedUntil;
  }

  public Instant lockedUntil() {
    return lockedUntil;
  }
}
