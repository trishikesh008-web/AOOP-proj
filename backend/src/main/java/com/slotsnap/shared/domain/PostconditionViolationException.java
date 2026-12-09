package com.slotsnap.shared.domain;

/** Thrown by {@link Contracts#ensure(boolean, String, String)} when a post-condition fails. */
public class PostconditionViolationException extends DomainException {

  public PostconditionViolationException(String code, String message) {
    super(code, message);
  }
}
