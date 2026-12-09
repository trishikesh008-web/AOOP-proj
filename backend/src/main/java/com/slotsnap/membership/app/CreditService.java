package com.slotsnap.membership.app;

import com.slotsnap.membership.domain.CreditReason;
import com.slotsnap.membership.infra.CreditLedgerEntity;
import com.slotsnap.membership.infra.CreditLedgerRepository;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.Contracts;
import com.slotsnap.shared.domain.MemberId;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append-only class-credit ledger. Balances are derived from the ledger; a per-member row lock
 * serialises concurrent redemptions so a member can never spend more credits than they own.
 */
@Service
public class CreditService {

  private final CreditLedgerRepository ledger;
  private final JdbcTemplate jdbc;

  public CreditService(CreditLedgerRepository ledger, JdbcTemplate jdbc) {
    this.ledger = ledger;
    this.jdbc = jdbc;
  }

  public int balance(MemberId memberId) {
    Integer sum =
        jdbc.queryForObject(
            "select coalesce(sum(delta), 0) from credit_ledger where member_id = ?",
            Integer.class,
            memberId.value());
    return sum == null ? 0 : sum;
  }

  /** Current ledger period key for monthly grants, e.g. {@code 2026-12}. */
  public static String period(Instant instant) {
    return YearMonth.from(instant.atZone(ZoneOffset.UTC)).toString();
  }

  @Transactional
  public void grantMonthly(MemberId memberId, int credits, String periodKey) {
    if (credits <= 0) {
      return;
    }
    UUID memberUuid = lockMember(memberId);
    if (ledger.existsByMemberIdAndReasonAndPeriod(
        memberUuid, CreditReason.MONTHLY_GRANT, periodKey)) {
      return;
    }
    append(memberUuid, credits, CreditReason.MONTHLY_GRANT, null, periodKey);
  }

  @Transactional
  public void grantAdjustment(MemberId memberId, int credits, String note) {
    if (credits <= 0) {
      return;
    }
    UUID memberUuid = lockMember(memberId);
    append(memberUuid, credits, CreditReason.ADMIN_ADJUSTMENT, null, note);
  }

  /** Consumes one credit for a class booking; fails with {@code NO_CREDITS} when empty. */
  @Transactional
  public void consume(MemberId memberId, BookingId bookingId) {
    UUID memberUuid = lockMember(memberId);
    if (ledger.existsByBookingIdAndReason(bookingId.value(), CreditReason.CLASS_REDEMPTION)) {
      return;
    }
    int current = balance(memberId);
    Contracts.require(
        current > 0, "NO_CREDITS", "No class credits available for member " + memberId);
    append(memberUuid, -1, CreditReason.CLASS_REDEMPTION, bookingId.value(), null);
  }

  /** Returns the credit consumed for a cancelled booking, at most once. */
  @Transactional
  public void refund(MemberId memberId, BookingId bookingId) {
    UUID memberUuid = lockMember(memberId);
    boolean consumed =
        ledger.existsByBookingIdAndReason(bookingId.value(), CreditReason.CLASS_REDEMPTION);
    boolean alreadyRefunded =
        ledger.existsByBookingIdAndReason(bookingId.value(), CreditReason.REFUND);
    if (consumed && !alreadyRefunded) {
      append(memberUuid, 1, CreditReason.REFUND, bookingId.value(), null);
    }
  }

  public List<CreditLedgerEntity> history(MemberId memberId, int limit) {
    return ledger.findByMemberIdOrderByCreatedAtDesc(
        memberId.value(), PageRequest.of(0, Math.max(1, Math.min(limit, 100))));
  }

  private UUID lockMember(MemberId memberId) {
    List<UUID> locked =
        jdbc.queryForList(
            "select id from member where id = ? for update", UUID.class, memberId.value());
    ContractLock.require(locked.size() == 1, "Member " + memberId + " not found");
    return locked.get(0);
  }

  private void append(
      UUID memberId, int delta, CreditReason reason, UUID bookingId, String periodKey) {
    CreditLedgerEntity entry = new CreditLedgerEntity();
    entry.setMemberId(memberId);
    entry.setDelta(delta);
    entry.setReason(reason);
    entry.setBookingId(bookingId);
    entry.setPeriod(periodKey);
    int newBalance = balance(MemberId.of(memberId)) + delta;
    entry.setBalanceAfter(Math.max(0, newBalance));
    ledger.save(entry);
  }

  /** Small guard so a missing member surfaces as a typed failure without leaking SQL details. */
  private static final class ContractLock {
    static void require(boolean condition, String message) {
      Contracts.require(condition, "MEMBER_NOT_FOUND", message);
    }
  }
}
