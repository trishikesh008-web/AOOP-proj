package com.slotsnap.shared.domain;

/**
 * Base class for typed domain failures. Every subclass carries a stable machine-readable {@link
 * #code()} that is surfaced to API clients and asserted in tests.
 */
public abstract class DomainException extends RuntimeException {

  private final String code;

  protected DomainException(String code, String message) {
    super(message);
    this.code = code;
  }

  protected DomainException(String code, String message, Throwable cause) {
    super(message, cause);
    this.code = code;
  }

  public String code() {
    return code;
  }
}
