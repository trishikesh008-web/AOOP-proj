package com.slotsnap.shared.domain;

/** Thrown by {@link Contracts#invariant(boolean, String, String)} when a class invariant breaks. */
public class InvariantViolationException extends DomainException {

  public InvariantViolationException(String code, String message) {
    super(code, message);
  }
}
