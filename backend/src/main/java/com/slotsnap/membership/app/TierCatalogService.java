package com.slotsnap.membership.app;

import com.slotsnap.membership.api.TierInfo;
import com.slotsnap.membership.domain.MembershipTier;
import com.slotsnap.membership.domain.TierBenefits;
import com.slotsnap.membership.domain.TierCatalog;
import com.slotsnap.membership.infra.TierBenefitEntity;
import com.slotsnap.membership.infra.TierBenefitRepository;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TierCode;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads editable tier benefits from the database into an immutable {@link TierCatalog} and keeps a
 * cached snapshot. Admin edits replace the row and refresh the cache, so pricing and booking limits
 * pick up changes immediately.
 */
@Service
public class TierCatalogService {

  private final TierBenefitRepository repository;
  private volatile TierCatalog catalog = TierCatalog.defaults();

  public TierCatalogService(TierBenefitRepository repository) {
    this.repository = repository;
  }

  @PostConstruct
  @Transactional(readOnly = true)
  public void load() {
    refresh();
  }

  private void refresh() {
    Map<TierCode, TierBenefits> loaded = new EnumMap<>(TierCode.class);
    for (TierBenefitEntity entity : repository.findAll()) {
      loaded.put(
          entity.getTier(),
          new TierBenefits(
              entity.getBookingWindowDays(),
              entity.getDiscountPercent(),
              entity.getMonthlyCredits(),
              entity.getMaxActiveBookings(),
              entity.isAllowsPersonalTraining(),
              Money.of(entity.getMonthlyPrice())));
    }
    if (loaded.size() == TierCode.values().length) {
      catalog = new TierCatalog(loaded);
    }
  }

  public TierCatalog catalog() {
    return catalog;
  }

  public TierBenefits benefits(TierCode code) {
    return catalog.benefitsFor(code);
  }

  public TierInfo info(TierCode code) {
    TierBenefits b = benefits(code);
    MembershipTier tier = MembershipTier.from(code);
    return new TierInfo(
        code,
        tier.displayName(),
        tier.perkSummary(),
        b.bookingWindowDays(),
        b.discountPercent(),
        b.monthlyCredits(),
        b.maxActiveBookings(),
        b.allowsPersonalTraining(),
        b.monthlyPrice());
  }

  public List<TierInfo> all() {
    return Arrays.stream(TierCode.values()).map(this::info).toList();
  }

  /** Admin operation: edits tier benefits and refreshes the cache. */
  @Transactional
  public TierInfo update(
      TierCode code,
      int windowDays,
      int discountPercent,
      int monthlyCredits,
      int maxActiveBookings,
      boolean allowsPersonalTraining,
      BigDecimal monthlyPrice) {
    TierBenefits benefits =
        new TierBenefits(
            windowDays,
            discountPercent,
            monthlyCredits,
            maxActiveBookings,
            allowsPersonalTraining,
            Money.of(monthlyPrice));
    TierBenefitEntity entity =
        repository
            .findById(code)
            .orElseThrow(() -> new IllegalStateException("Missing tier row " + code));
    entity.setBookingWindowDays(benefits.bookingWindowDays());
    entity.setDiscountPercent(benefits.discountPercent());
    entity.setMonthlyCredits(benefits.monthlyCredits());
    entity.setMaxActiveBookings(benefits.maxActiveBookings());
    entity.setAllowsPersonalTraining(benefits.allowsPersonalTraining());
    entity.setMonthlyPrice(benefits.monthlyPrice().amount());
    entity.setUpdatedAt(Instant.now());
    repository.save(entity);
    refresh();
    return info(code);
  }
}
