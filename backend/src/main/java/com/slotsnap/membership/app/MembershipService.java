package com.slotsnap.membership.app;

import com.slotsnap.membership.api.MembershipEntitlements;
import com.slotsnap.membership.api.SubscriptionView;
import com.slotsnap.membership.api.TierInfo;
import com.slotsnap.membership.domain.Proration;
import com.slotsnap.membership.domain.SubscriptionStatus;
import com.slotsnap.membership.domain.TierBenefits;
import com.slotsnap.membership.domain.events.MembershipCancelled;
import com.slotsnap.membership.domain.events.MembershipExpired;
import com.slotsnap.membership.domain.events.MembershipExpiring;
import com.slotsnap.membership.domain.events.MembershipSubscribed;
import com.slotsnap.membership.domain.events.MembershipUpgraded;
import com.slotsnap.membership.infra.MemberEntity;
import com.slotsnap.membership.infra.MemberRepository;
import com.slotsnap.membership.infra.SubscriptionEntity;
import com.slotsnap.membership.infra.SubscriptionRepository;
import com.slotsnap.payments.api.PaymentPort;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.Contracts;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.SubscriptionId;
import com.slotsnap.shared.domain.TierCode;
import com.slotsnap.shared.outbox.OutboxWriter;
import com.slotsnap.shared.web.NotFoundException;
import com.slotsnap.shared.web.UnprocessableRequestException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Membership lifecycle: trial, purchase, pro-rated upgrade, cancellation, monthly credit grants,
 * expiry and renewal reminders. Prices are taken from the admin-editable tier catalog.
 */
@Service
public class MembershipService implements MembershipEntitlements {

  private static final Logger log = LoggerFactory.getLogger(MembershipService.class);
  private static final int PERIOD_DAYS = 30;

  private final MemberRepository members;
  private final SubscriptionRepository subscriptions;
  private final TierCatalogService tiers;
  private final CreditService credits;
  private final PaymentPort payments;
  private final OutboxWriter outbox;
  private final boolean jobsEnabled;

  public MembershipService(
      MemberRepository members,
      SubscriptionRepository subscriptions,
      TierCatalogService tiers,
      CreditService credits,
      @Lazy PaymentPort payments,
      OutboxWriter outbox,
      @Value("${app.jobs.enabled:true}") boolean jobsEnabled) {
    this.members = members;
    this.subscriptions = subscriptions;
    this.tiers = tiers;
    this.credits = credits;
    this.payments = payments;
    this.outbox = outbox;
    this.jobsEnabled = jobsEnabled;
  }

  /** Updates the member's contact number (null leaves it unchanged). */
  @Transactional
  public void updatePhone(MemberId memberId, String phone) {
    MemberEntity member = requireMember(memberId);
    if (phone != null) {
      member.setPhone(phone);
    }
    members.save(member);
  }

  /** Updates notification channel preferences; null leaves a channel unchanged. */
  @Transactional
  public void updatePreferences(MemberId memberId, Boolean emailOptIn, Boolean pushOptIn) {
    MemberEntity member = requireMember(memberId);
    if (emailOptIn != null) {
      member.setEmailOptIn(emailOptIn);
    }
    if (pushOptIn != null) {
      member.setPushOptIn(pushOptIn);
    }
    members.save(member);
  }

  private MemberEntity requireMember(MemberId memberId) {
    return members
        .findById(memberId.value())
        .orElseThrow(
            () -> new NotFoundException("MEMBER_NOT_FOUND", "Member " + memberId + " not found"));
  }

  /** Grants a 30-day Basic trial so a new member can book immediately after registering. */
  @Transactional
  public SubscriptionView startTrial(MemberId memberId) {
    Optional<SubscriptionEntity> existing = subscriptions.findActive(memberId.value());
    if (existing.isPresent()) {
      return view(existing.get());
    }
    Instant now = Instant.now();
    SubscriptionEntity entity = newSubscription(memberId, TierCode.BASIC, now, Money.ZERO);
    subscriptions.save(entity);
    credits.grantMonthly(
        memberId, tiers.benefits(TierCode.BASIC).monthlyCredits(), CreditService.period(now));
    outbox.append(
        MembershipSubscribed.now(
            SubscriptionId.of(entity.getId()), memberId, TierCode.BASIC, entity.getExpiresAt()),
        "subscription",
        entity.getId());
    return view(entity);
  }

  /** Buys a tier, or upgrades in place when an active subscription already exists. */
  @Transactional
  public SubscriptionView subscribe(MemberId memberId, TierCode tier, String idempotencyKey) {
    Contracts.require(
        members.existsById(memberId.value()),
        "MEMBER_NOT_FOUND",
        "Member " + memberId + " does not exist");
    Optional<SubscriptionEntity> active = subscriptions.findActive(memberId.value());
    if (active.isPresent()) {
      return upgrade(memberId, active.get(), tier, idempotencyKey);
    }
    TierBenefits benefits = tiers.benefits(tier);
    Money price = benefits.monthlyPrice();
    Instant now = Instant.now();
    SubscriptionEntity entity = newSubscription(memberId, tier, now, price);
    subscriptions.save(entity);
    if (price.isPositive()) {
      payments.chargeMembership(
          memberId,
          SubscriptionId.of(entity.getId()),
          price,
          "SlotSnap " + tier + " membership (30 days)",
          idempotencyKey);
    }
    credits.grantMonthly(memberId, benefits.monthlyCredits(), CreditService.period(now));
    outbox.append(
        MembershipSubscribed.now(
            SubscriptionId.of(entity.getId()), memberId, tier, entity.getExpiresAt()),
        "subscription",
        entity.getId());
    return view(entity);
  }

  private SubscriptionView upgrade(
      MemberId memberId, SubscriptionEntity active, TierCode target, String idempotencyKey) {
    TierCode current = active.getTier();
    if (current == target) {
      throw new UnprocessableRequestException(
          "SAME_TIER", "The member is already on the " + target + " tier");
    }
    TierBenefits currentBenefits = tiers.benefits(current);
    TierBenefits targetBenefits = tiers.benefits(target);
    if (targetBenefits.monthlyPrice().compareTo(currentBenefits.monthlyPrice()) <= 0) {
      throw new UnprocessableRequestException(
          "TIER_DOWNGRADE_NOT_ALLOWED",
          "Only upgrades are supported; cancel and re-subscribe to move to a lower tier");
    }
    Instant now = Instant.now();
    Money charge =
        Proration.upgradeCharge(
            currentBenefits.monthlyPrice(),
            targetBenefits.monthlyPrice(),
            active.getStartedAt(),
            active.getExpiresAt(),
            now);
    if (charge.isPositive()) {
      payments.chargeMembership(
          memberId,
          SubscriptionId.of(active.getId()),
          charge,
          "Pro-rated upgrade " + current + " -> " + target,
          idempotencyKey == null ? null : idempotencyKey + "-upgrade");
    }
    active.setTier(target);
    active.setPricePaid(targetBenefits.monthlyPrice().amount());
    subscriptions.save(active);
    int extraCredits =
        Math.max(0, targetBenefits.monthlyCredits() - currentBenefits.monthlyCredits());
    credits.grantAdjustment(memberId, extraCredits, "Upgrade bonus " + target);
    outbox.append(
        MembershipUpgraded.now(
            SubscriptionId.of(active.getId()), memberId, current, target, charge),
        "subscription",
        active.getId());
    return view(active);
  }

  /** Cancels the active subscription; membership stays usable until the period ends. */
  @Transactional
  public SubscriptionView cancel(MemberId memberId) {
    SubscriptionEntity active =
        subscriptions
            .findActive(memberId.value())
            .orElseThrow(
                () ->
                    new NotFoundException(
                        "SUBSCRIPTION_NOT_FOUND", "No active subscription to cancel"));
    active.setStatus(SubscriptionStatus.CANCELLED);
    active.setCancelledAt(Instant.now());
    subscriptions.save(active);
    outbox.append(
        MembershipCancelled.now(SubscriptionId.of(active.getId()), memberId, active.getExpiresAt()),
        "subscription",
        active.getId());
    return view(active);
  }

  public Optional<SubscriptionView> activeSubscription(MemberId memberId) {
    return subscriptions.findActive(memberId.value()).map(this::view);
  }

  public List<SubscriptionView> history(MemberId memberId) {
    return subscriptions.findByMemberIdOrderByStartedAtDesc(memberId.value()).stream()
        .map(this::view)
        .toList();
  }

  @Override
  public Entitlement entitlements(MemberId memberId) {
    Optional<SubscriptionEntity> active = subscriptions.findActive(memberId.value());
    int balance = credits.balance(memberId);
    if (active.isEmpty()) {
      return new Entitlement(memberId, false, TierCode.BASIC, 0, 0, 0, 0, false, balance, null);
    }
    SubscriptionEntity sub = active.get();
    TierBenefits benefits = tiers.benefits(sub.getTier());
    return new Entitlement(
        memberId,
        sub.getStatus() == SubscriptionStatus.ACTIVE,
        sub.getTier(),
        benefits.bookingWindowDays(),
        benefits.discountPercent(),
        benefits.monthlyCredits(),
        benefits.maxActiveBookings(),
        benefits.allowsPersonalTraining(),
        balance,
        sub.getExpiresAt());
  }

  @Override
  public int creditBalance(MemberId memberId) {
    return credits.balance(memberId);
  }

  @Override
  public void consumeCredit(MemberId memberId, BookingId bookingId) {
    credits.consume(memberId, bookingId);
  }

  @Override
  public void refundCredit(MemberId memberId, BookingId bookingId) {
    credits.refund(memberId, bookingId);
  }

  @Override
  public List<TierInfo> tiers() {
    return tiers.all();
  }

  @Override
  public TierInfo tier(TierCode code) {
    return tiers.info(code);
  }

  /** Expires subscriptions whose period ended. Runs every minute in production. */
  @Scheduled(fixedDelayString = "${app.jobs.expiry-interval-ms:60000}")
  @Transactional
  public void expireSubscriptions() {
    if (!jobsEnabled) {
      return;
    }
    Instant now = Instant.now();
    for (SubscriptionEntity sub :
        subscriptions.findByStatusAndExpiresAtBefore(SubscriptionStatus.ACTIVE, now)) {
      sub.setStatus(SubscriptionStatus.EXPIRED);
      subscriptions.save(sub);
      outbox.append(
          MembershipExpired.now(
              SubscriptionId.of(sub.getId()), MemberId.of(sub.getMemberId()), sub.getExpiresAt()),
          "subscription",
          sub.getId());
      log.info("Membership {} expired", sub.getId());
    }
  }

  /** Daily renewal reminder for subscriptions ending within three days. */
  @Scheduled(cron = "${app.jobs.reminder-cron:0 0 9 * * *}")
  @Transactional
  public void renewalReminders() {
    if (!jobsEnabled) {
      return;
    }
    Instant now = Instant.now();
    Instant horizon = now.plus(3, ChronoUnit.DAYS);
    for (SubscriptionEntity sub :
        subscriptions.findByStatusAndExpiresAtBetween(SubscriptionStatus.ACTIVE, now, horizon)) {
      long days = Math.max(0, Duration.between(now, sub.getExpiresAt()).toDays());
      outbox.append(
          MembershipExpiring.now(
              SubscriptionId.of(sub.getId()),
              MemberId.of(sub.getMemberId()),
              sub.getExpiresAt(),
              days),
          "subscription",
          sub.getId());
    }
  }

  /** Grants the monthly class credits once per calendar month. */
  @Scheduled(cron = "${app.jobs.credits-cron:0 10 0 * * *}")
  @Transactional
  public void grantMonthlyCredits() {
    if (!jobsEnabled) {
      return;
    }
    String period = CreditService.period(Instant.now());
    for (SubscriptionEntity sub : subscriptions.findByStatus(SubscriptionStatus.ACTIVE)) {
      int monthly = tiers.benefits(sub.getTier()).monthlyCredits();
      credits.grantMonthly(MemberId.of(sub.getMemberId()), monthly, period);
    }
  }

  private SubscriptionEntity newSubscription(
      MemberId memberId, TierCode tier, Instant now, Money price) {
    SubscriptionEntity entity = new SubscriptionEntity();
    entity.setMemberId(memberId.value());
    entity.setTier(tier);
    entity.setStatus(SubscriptionStatus.ACTIVE);
    entity.setStartedAt(now);
    entity.setExpiresAt(now.plus(PERIOD_DAYS, ChronoUnit.DAYS));
    entity.setPricePaid(price.amount());
    return entity;
  }

  private SubscriptionView view(SubscriptionEntity entity) {
    long days = Math.max(0, Duration.between(Instant.now(), entity.getExpiresAt()).toDays());
    return new SubscriptionView(
        SubscriptionId.of(entity.getId()),
        entity.getTier(),
        entity.getStatus(),
        entity.getStartedAt(),
        entity.getExpiresAt(),
        Money.of(entity.getPricePaid() == null ? BigDecimal.ZERO : entity.getPricePaid()),
        days);
  }
}
