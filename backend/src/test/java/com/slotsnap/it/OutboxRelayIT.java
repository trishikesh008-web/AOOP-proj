package com.slotsnap.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.slotsnap.booking.domain.events.BookingConfirmed;
import com.slotsnap.config.AppProperties;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.outbox.OutboxRelay;
import com.slotsnap.shared.outbox.OutboxWriter;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The transactional-outbox guarantees: an event is only visible when its business transaction
 * commits, a committed event survives a crash before the relay runs, a redelivered event is handled
 * once, and two relays can share the queue without delivering the same row twice.
 */
class OutboxRelayIT extends AbstractIntegrationTest {

  @Autowired private OutboxWriter outboxWriter;
  @Autowired private PlatformTransactionManager transactionManager;

  @Test
  @DisplayName("a rolled-back transaction leaves no outbox row (crash before commit)")
  void rolledBackTransactionLeavesNoOutboxRow() {
    MemberFixture member = createMember("rollback");
    UUID bookingId = UUID.randomUUID();
    BookingConfirmed event =
        BookingConfirmed.now(
            BookingId.of(bookingId),
            MemberId.of(member.memberId()),
            "COURT",
            "SS-IT00002",
            Money.rupees(500),
            Instant.now());
    TransactionTemplate transaction = new TransactionTemplate(transactionManager);

    assertThatThrownBy(
            () ->
                transaction.executeWithoutResult(
                    status -> {
                      outboxWriter.append(event, "booking", bookingId);
                      throw new IllegalStateException("simulated crash before the commit");
                    }))
        .isInstanceOf(IllegalStateException.class);

    assertThat(count("select count(*) from outbox_event where id = ?", event.eventId()))
        .as("the event must disappear with the transaction that wrote it")
        .isZero();
    assertThat(count("select count(*) from outbox_event")).isZero();
  }

  @Test
  @DisplayName("a committed event is still published after a restart that happens before the relay")
  void committedEventSurvivesCrashBeforePublish() {
    MemberFixture member = createMember("restart");
    UUID eventId = insertConfirmedEvent(member, UUID.randomUUID());

    // The relay is disabled in the test profile, which is the crash: the row is committed but no
    // relay ever ran. Nothing in memory holds the event, only the database does.
    assertThat(count("select count(*) from outbox_event where published_at is not null")).isZero();
    assertThat(count("select count(*) from audit_log")).isZero();

    // A fresh relay instance stands in for the restarted process.
    OutboxRelay restarted = new OutboxRelay(jdbc, deliveryService, propertiesWithBatch(10), true);
    restarted.drainNow();

    assertThat(
            count(
                "select count(*) from outbox_event where id = ? and published_at is not null",
                eventId))
        .as("the restarted relay publishes the event left in the outbox")
        .isEqualTo(1);
    assertThat(auditRowsFor(eventId)).isEqualTo(1);
    assertThat(count("select count(*) from notification where user_id = ?", member.userId()))
        .as("the notification listener ran from the outbox, not from memory")
        .isPositive();
  }

  @Test
  @DisplayName("a duplicate delivery of the same event is applied once")
  void duplicateDeliveryIsAppliedOnce() {
    MemberFixture member = createMember("duplicate");
    UUID eventId = insertConfirmedEvent(member, UUID.randomUUID());

    deliveryService.deliver(eventId);
    int notificationsAfterFirstDelivery = count("select count(*) from notification");
    assertThat(auditRowsFor(eventId)).isEqualTo(1);
    assertThat(count("select count(*) from outbox_event where published_at is not null"))
        .isEqualTo(1);

    // At-least-once transport: the acknowledgement was lost, so the same row is delivered again.
    jdbc.update("update outbox_event set published_at = null where id = ?", eventId);
    deliveryService.deliver(eventId);

    assertThat(
            count(
                "select count(*) from outbox_event where id = ? and published_at is not null",
                eventId))
        .isEqualTo(1);
    assertThat(auditRowsFor(eventId))
        .as("the processed_event claim stops the audit consumer from running twice")
        .isEqualTo(1);
    assertThat(count("select count(*) from notification"))
        .as("no duplicate notification is created")
        .isEqualTo(notificationsAfterFirstDelivery);
    assertThat(count("select count(*) from outbox_dead_letter")).isZero();
  }

  @Test
  @DisplayName("two relays lease from one queue and never deliver the same event twice")
  void twoRelaysShareTheQueueWithoutDoubleDelivery() throws Exception {
    MemberFixture member = createMember("relays");
    int events = 30;
    List<UUID> eventIds =
        IntStream.range(0, events)
            .mapToObj(i -> insertConfirmedEvent(member, UUID.randomUUID()))
            .toList();

    // Small batches and two instances force the SKIP LOCKED lease to interleave.
    OutboxRelay first = new OutboxRelay(jdbc, deliveryService, propertiesWithBatch(5), true);
    OutboxRelay second = new OutboxRelay(jdbc, deliveryService, propertiesWithBatch(5), true);
    runTogether(first, second);

    assertThat(count("select count(*) from outbox_event where published_at is not null"))
        .as("every event is published")
        .isEqualTo(events);
    assertThat(count("select count(*) from audit_log"))
        .as("one audit row per event means no event was delivered twice")
        .isEqualTo(events);
    assertThat(count("select count(distinct event_id) from processed_event")).isEqualTo(events);
    assertThat(count("select count(*) from outbox_dead_letter")).isZero();
    for (UUID eventId : eventIds) {
      assertThat(auditRowsFor(eventId)).isEqualTo(1);
    }
  }

  private void runTogether(OutboxRelay first, OutboxRelay second) throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CyclicBarrier startLine = new CyclicBarrier(2);
    try {
      List<Future<?>> futures =
          List.of(
              pool.submit(() -> drainRepeatedly(first, startLine)),
              pool.submit(() -> drainRepeatedly(second, startLine)));
      for (Future<?> future : futures) {
        future.get(120, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
  }

  /** Runs ten polls; each poll leases up to five rows, so both relays must cooperate. */
  private Void drainRepeatedly(OutboxRelay relay, CyclicBarrier startLine) throws Exception {
    startLine.await(30, TimeUnit.SECONDS);
    for (int poll = 0; poll < 10; poll++) {
      relay.poll();
    }
    return null;
  }

  private UUID insertConfirmedEvent(MemberFixture member, UUID bookingId) {
    UUID eventId = UUID.randomUUID();
    Instant now = Instant.now();
    String payload =
        ("{\"eventId\":\"%s\",\"occurredAt\":\"%s\",\"bookingId\":{\"value\":\"%s\"},"
                + "\"memberId\":{\"value\":\"%s\"},\"kind\":\"COURT\",\"reference\":\"SS-IT00001\","
                + "\"amount\":{\"amount\":500.00,\"currency\":\"INR\"},\"slotStart\":\"%s\"}")
            .formatted(eventId, now, bookingId, member.memberId(), now);
    jdbc.update(
        "insert into outbox_event (id, event_type, aggregate_type, aggregate_id, payload,"
            + " occurred_at, next_attempt_at)"
            + " values (?, 'booking.confirmed', 'booking', ?, ?::jsonb, now(), now())",
        eventId,
        bookingId,
        payload);
    return eventId;
  }

  private int auditRowsFor(UUID eventId) {
    return count(
        "select count(*) from audit_log where details ->> 'eventId' = ?", eventId.toString());
  }

  private AppProperties propertiesWithBatch(int batchSize) {
    return new AppProperties(
        properties.security(),
        properties.booking(),
        properties.pricing(),
        new AppProperties.Outbox(1000, batchSize, 5, 50),
        properties.notifications(),
        properties.seed(),
        properties.demo(),
        properties.razorpay());
  }
}
