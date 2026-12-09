package com.slotsnap.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Exhaustive transition-table test: every (state, target) pair is checked. This is the evidence
 * that the state pattern accepts only the documented lifecycle.
 */
class BookingStateTest {

  private static final Map<BookingStatus, Set<BookingStatus>> LEGAL =
      Map.of(
          BookingStatus.REQUESTED,
          EnumSet.of(
              BookingStatus.PENDING_PAYMENT,
              BookingStatus.CONFIRMED,
              BookingStatus.CANCELLED,
              BookingStatus.EXPIRED),
          BookingStatus.PENDING_PAYMENT,
          EnumSet.of(BookingStatus.CONFIRMED, BookingStatus.EXPIRED, BookingStatus.CANCELLED),
          BookingStatus.CONFIRMED,
          EnumSet.of(BookingStatus.COMPLETED, BookingStatus.CANCELLED, BookingStatus.NO_SHOW),
          BookingStatus.COMPLETED,
          EnumSet.noneOf(BookingStatus.class),
          BookingStatus.CANCELLED,
          EnumSet.noneOf(BookingStatus.class),
          BookingStatus.EXPIRED,
          EnumSet.noneOf(BookingStatus.class),
          BookingStatus.NO_SHOW,
          EnumSet.noneOf(BookingStatus.class));

  @Test
  void everyStateTargetPairMatchesTheTransitionTable() {
    for (BookingStatus from : BookingStatus.values()) {
      BookingState state = BookingState.from(from);
      assertThat(state.status()).isEqualTo(from);
      for (BookingStatus target : BookingStatus.values()) {
        boolean legal = LEGAL.get(from).contains(target);
        if (legal) {
          assertThat(state.transitionTo(target).status())
              .as("%s -> %s must be allowed", from, target)
              .isEqualTo(target);
        } else {
          assertThatThrownBy(() -> state.transitionTo(target))
              .as("%s -> %s must be rejected", from, target)
              .isInstanceOf(IllegalStateTransitionException.class);
        }
      }
    }
  }

  @Test
  void terminalStatesHaveNoTransitions() {
    for (BookingStatus status :
        EnumSet.of(
            BookingStatus.COMPLETED,
            BookingStatus.CANCELLED,
            BookingStatus.EXPIRED,
            BookingStatus.NO_SHOW)) {
      BookingState state = BookingState.from(status);
      assertThat(state.isTerminal()).isTrue();
      assertThat(state.occupiesSeat()).isFalse();
      assertThat(state.allowedTransitions()).isEmpty();
    }
  }

  @Test
  void initialStateRequestsASeatAndNeedsPayment() {
    BookingState initial = BookingState.initial();
    assertThat(initial.status()).isEqualTo(BookingStatus.REQUESTED);
    assertThat(initial.occupiesSeat()).isTrue();
    assertThat(initial.awaitingPayment()).isTrue();
  }

  @Test
  void pendingPaymentKeepsTheSeatHeldAndNeedsPayment() {
    BookingState pending = BookingState.from(BookingStatus.PENDING_PAYMENT);
    assertThat(pending.occupiesSeat()).isTrue();
    assertThat(pending.awaitingPayment()).isTrue();
  }
}
