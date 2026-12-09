package com.slotsnap.shared.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** One test per contract clause, as required: pre, post and invariant. */
class ContractsTest {

  @Test
  void requirePassesWhenTheConditionHolds() {
    assertThatCode(() -> Contracts.require(1 > 0, "OK", "must hold")).doesNotThrowAnyException();
  }

  @Test
  void requireThrowsTypedPreconditionViolationWithCode() {
    assertThatThrownBy(() -> Contracts.require(false, "SEAT_TAKEN", "Seat already taken"))
        .isInstanceOf(PreconditionViolationException.class)
        .hasMessage("Seat already taken")
        .hasFieldOrPropertyWithValue("code", "SEAT_TAKEN");
  }

  @Test
  void ensureThrowsTypedPostconditionViolationWithCode() {
    assertThatThrownBy(() -> Contracts.ensure(false, "REFUND_ONLY_ONCE", "Refund already paid"))
        .isInstanceOf(PostconditionViolationException.class)
        .hasFieldOrPropertyWithValue("code", "REFUND_ONLY_ONCE");
  }

  @Test
  void invariantThrowsTypedInvariantViolationWithCode() {
    assertThatThrownBy(() -> Contracts.invariant(false, "CAPACITY", "Seats exceed capacity"))
        .isInstanceOf(InvariantViolationException.class)
        .hasFieldOrPropertyWithValue("code", "CAPACITY");
  }

  @Test
  void allThreePassWhenTheConditionHolds() {
    assertThatCode(
            () -> {
              Contracts.require(true, "A", "a");
              Contracts.ensure(true, "B", "b");
              Contracts.invariant(true, "C", "c");
            })
        .doesNotThrowAnyException();
  }
}
