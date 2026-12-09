package com.slotsnap.shared.domain;

/** Thrown by {@link Contracts#require(boolean, String, String)} when a pre-condition fails. */
public class PreconditionViolationException extends DomainException {

  public PreconditionViolationException(String code, String message) {
    super(code, message);
  }
}
