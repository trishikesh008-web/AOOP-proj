package com.slotsnap.shared.domain;

/** Raised when a platform invariant (crypto provider, serialization) is missing. */
public class IntegrityException extends RuntimeException {

  public IntegrityException(String message) {
    super(message);
  }

  public IntegrityException(String message, Throwable cause) {
    super(message, cause);
  }
}
