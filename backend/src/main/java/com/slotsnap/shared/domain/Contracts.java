package com.slotsnap.shared.domain;

/**
 * Explicit design-by-contract helper used by domain operations.
 *
 * <p>Every check throws a typed exception with a stable {@code code} and a message that names the
 * violated clause, which makes failures obvious in logs and precise in unit tests.
 */
public final class Contracts {

  private Contracts() {}

  /**
   * Pre-condition: something that must be true before an operation runs.
   *
   * @throws PreconditionViolationException when {@code condition} is false
   */
  public static void require(boolean condition, String code, String message) {
    if (!condition) {
      throw new PreconditionViolationException(code, message);
    }
  }

  /**
   * Post-condition: something that the operation guarantees on return.
   *
   * @throws PostconditionViolationException when {@code condition} is false
   */
  public static void ensure(boolean condition, String code, String message) {
    if (!condition) {
      throw new PostconditionViolationException(code, message);
    }
  }

  /**
   * Class invariant: something that must always hold for a value/aggregate.
   *
   * @throws InvariantViolationException when {@code condition} is false
   */
  public static void invariant(boolean condition, String code, String message) {
    if (!condition) {
      throw new InvariantViolationException(code, message);
    }
  }
}
