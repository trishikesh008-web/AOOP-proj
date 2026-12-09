package com.slotsnap.booking.app;

import com.slotsnap.booking.domain.pricing.PriceBreakdown;
import com.slotsnap.booking.domain.pricing.PriceCalculator;
import com.slotsnap.booking.domain.pricing.PricingKind;
import com.slotsnap.booking.domain.pricing.PricingPolicy;
import com.slotsnap.booking.domain.pricing.PricingRule;
import com.slotsnap.booking.infra.PricingRuleEntity;
import com.slotsnap.booking.infra.PricingRuleRepository;
import com.slotsnap.config.AppProperties;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TierCode;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the active {@link PricingPolicy}: loads admin rules from the database, caches an immutable
 * policy, and prices bookings. Changing a rule rebuilds the policy so the next quote uses it.
 */
@Service
public class PricingService {

  private final PricingRuleRepository rules;
  private final AppProperties properties;
  private volatile PricingPolicy policy;
  private volatile PriceCalculator calculator;

  public PricingService(PricingRuleRepository rules, AppProperties properties) {
    this.rules = rules;
    this.properties = properties;
    this.policy = defaultPolicy();
    this.calculator = new PriceCalculator(policy);
  }

  @PostConstruct
  @Transactional(readOnly = true)
  public void load() {
    refresh();
  }

  private PricingPolicy defaultPolicy() {
    AppProperties.Pricing pricing = properties.pricing();
    return PricingPolicy.defaults(
        new BigDecimal(pricing.defaultPeakMultiplier()),
        new BigDecimal(pricing.defaultOffpeakMultiplier()),
        new BigDecimal(pricing.defaultWeekendMultiplier()));
  }

  private void refresh() {
    List<PricingRuleEntity> active = rules.findByActiveTrueOrderByPriorityDesc();
    if (active.isEmpty()) {
      return;
    }
    List<PricingRule> mapped =
        active.stream()
            .map(
                e ->
                    new PricingRule(
                        e.getName(),
                        e.getKind(),
                        toDays(e.getDaysOfWeek()),
                        e.getStartTime(),
                        e.getEndTime(),
                        e.getMultiplier(),
                        e.getPriority(),
                        e.isActive()))
            .toList();
    policy = new PricingPolicy(mapped);
    calculator = new PriceCalculator(policy);
  }

  private static Set<DayOfWeek> toDays(Integer[] days) {
    EnumSet<DayOfWeek> result = EnumSet.noneOf(DayOfWeek.class);
    for (Integer day : days) {
      result.add(DayOfWeek.of(day));
    }
    return result;
  }

  /** Prices a booking at the given instant in the facility's time zone. */
  public PriceBreakdown quote(
      Money baseAmount,
      Instant start,
      ZoneId zone,
      TierCode tier,
      int discountPercent,
      boolean creditAvailable,
      boolean classBooking) {
    LocalDateTime local = LocalDateTime.ofInstant(start, zone);
    return calculator.price(
        baseAmount, local, tier, discountPercent, creditAvailable, classBooking);
  }

  public PricingPolicy policy() {
    return policy;
  }

  public List<PricingRuleEntity> rules() {
    return rules.findAll();
  }

  /** Admin: creates a pricing rule and refreshes the live policy. */
  @Transactional
  public PricingRuleEntity createRule(
      String name,
      PricingKind kind,
      Set<DayOfWeek> days,
      java.time.LocalTime startTime,
      java.time.LocalTime endTime,
      BigDecimal multiplier,
      int priority,
      boolean active) {
    PricingRuleEntity entity = new PricingRuleEntity();
    apply(entity, name, kind, days, startTime, endTime, multiplier, priority, active);
    PricingRuleEntity saved = rules.save(entity);
    refresh();
    return saved;
  }

  /** Admin: edits a pricing rule and refreshes the live policy. */
  @Transactional
  public PricingRuleEntity updateRule(
      UUID id,
      String name,
      PricingKind kind,
      Set<DayOfWeek> days,
      java.time.LocalTime startTime,
      java.time.LocalTime endTime,
      BigDecimal multiplier,
      int priority,
      boolean active) {
    PricingRuleEntity entity =
        rules
            .findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Pricing rule not found"));
    apply(entity, name, kind, days, startTime, endTime, multiplier, priority, active);
    PricingRuleEntity saved = rules.save(entity);
    refresh();
    return saved;
  }

  /** Admin: deletes a pricing rule. */
  @Transactional
  public void deleteRule(UUID id) {
    rules.deleteById(id);
    refresh();
  }

  private void apply(
      PricingRuleEntity entity,
      String name,
      PricingKind kind,
      Set<DayOfWeek> days,
      java.time.LocalTime startTime,
      java.time.LocalTime endTime,
      BigDecimal multiplier,
      int priority,
      boolean active) {
    entity.setName(name);
    entity.setKind(kind);
    entity.setDaysOfWeek(days.stream().map(DayOfWeek::getValue).sorted().toArray(Integer[]::new));
    entity.setStartTime(startTime);
    entity.setEndTime(endTime);
    entity.setMultiplier(multiplier);
    entity.setPriority(priority);
    entity.setActive(active);
    entity.setUpdatedAt(Instant.now());
  }

  /** Seeds the three default bands when the table is empty (used by the demo seeder). */
  @Transactional
  public void seedDefaultsIfEmpty() {
    if (rules.count() > 0) {
      return;
    }
    AppProperties.Pricing pricing = properties.pricing();
    Set<DayOfWeek> weekdays =
        EnumSet.of(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY);
    Set<DayOfWeek> weekend = EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
    createRule(
        "Weekend",
        PricingKind.WEEKEND,
        weekend,
        null,
        null,
        new BigDecimal(pricing.defaultWeekendMultiplier()),
        100,
        true);
    createRule(
        "Weekday morning peak",
        PricingKind.PEAK,
        weekdays,
        java.time.LocalTime.of(6, 0),
        java.time.LocalTime.of(9, 0),
        new BigDecimal(pricing.defaultPeakMultiplier()),
        90,
        true);
    createRule(
        "Weekday evening peak",
        PricingKind.PEAK,
        weekdays,
        java.time.LocalTime.of(17, 0),
        java.time.LocalTime.of(21, 0),
        new BigDecimal(pricing.defaultPeakMultiplier()),
        90,
        true);
    createRule(
        "Off-peak",
        PricingKind.OFFPEAK,
        EnumSet.allOf(DayOfWeek.class),
        null,
        null,
        new BigDecimal(pricing.defaultOffpeakMultiplier()),
        0,
        true);
  }

  /** Supported sports are re-exported for admin forms. */
  public static List<String> pricingKinds() {
    return Arrays.stream(PricingKind.values()).map(Enum::name).toList();
  }
}
