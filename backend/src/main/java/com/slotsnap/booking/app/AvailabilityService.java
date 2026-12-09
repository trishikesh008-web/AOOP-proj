package com.slotsnap.booking.app;

import com.slotsnap.booking.domain.Slot;
import com.slotsnap.booking.domain.pricing.PriceBreakdown;
import com.slotsnap.booking.infra.BookingEntity;
import com.slotsnap.booking.infra.BookingRepository;
import com.slotsnap.facility.api.CourtRules;
import com.slotsnap.facility.api.FacilityCatalog;
import com.slotsnap.membership.api.MembershipEntitlements;
import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Builds the court-slot calendar with live availability and per-slot price previews. */
@Service
public class AvailabilityService {

  private final FacilityCatalog facility;
  private final BookingRepository bookings;
  private final PricingService pricing;
  private final MembershipEntitlements entitlements;

  public AvailabilityService(
      FacilityCatalog facility,
      BookingRepository bookings,
      PricingService pricing,
      MembershipEntitlements entitlements) {
    this.facility = facility;
    this.bookings = bookings;
    this.pricing = pricing;
    this.entitlements = entitlements;
  }

  /** Availability for one court on one local date. */
  public CourtDay availability(CourtId courtId, LocalDate date, MemberId viewer) {
    CourtRules rules = facility.courtRules(courtId);
    ZoneId zone = rules.zone();
    ZonedDateTime dayStart = date.atStartOfDay(zone);
    Instant from = dayStart.toInstant();
    Instant to = dayStart.plusDays(1).toInstant();

    List<BookingEntity> taken = bookings.findCourtOverlapping(courtId.value(), from, to);
    MembershipEntitlements.Entitlement entitlement =
        viewer == null ? null : entitlements.entitlements(viewer);

    List<SlotOption> slots = new ArrayList<>();
    LocalTime cursor = rules.opensAt();
    while (cursor.isBefore(rules.closesAt())) {
      LocalTime next = cursor.plusMinutes(30);
      if (next.isAfter(rules.closesAt()) && !next.equals(rules.closesAt())) {
        break;
      }
      Instant start = date.atTime(cursor).atZone(zone).toInstant();
      Instant end = date.atTime(next).atZone(zone).toInstant();
      boolean maintenance =
          rules.maintenance().stream()
              .anyMatch(m -> m.startsAt().isBefore(end) && start.isBefore(m.endsAt()));
      boolean booked =
          taken.stream()
              .anyMatch(b -> b.getSlotStart().isBefore(end) && start.isBefore(b.getSlotEnd()));
      boolean past = !start.isAfter(Instant.now());
      String status;
      if (past) {
        status = "PAST";
      } else if (maintenance) {
        status = "MAINTENANCE";
      } else if (booked) {
        status = "BOOKED";
      } else {
        status = "FREE";
      }
      PriceBreakdown price = null;
      if (entitlement != null && entitlement.active()) {
        price =
            pricing.quote(
                rules.basePrice(),
                start,
                zone,
                entitlement.tier(),
                entitlement.discountPercent(),
                false,
                false);
      }
      slots.add(new SlotOption(Slot.of(courtId, start, end), status, price));
      cursor = next;
    }
    return new CourtDay(
        courtId,
        rules.name(),
        zone.getId().equals("Asia/Kolkata") ? "Asia/Kolkata" : zone.getId(),
        date,
        rules.opensAt(),
        rules.closesAt(),
        slots);
  }

  /** Prices an arbitrary slot for the price-preview panel. */
  public PriceBreakdown preview(CourtId courtId, Instant start, Instant end, MemberId memberId) {
    CourtRules rules = facility.courtRules(courtId);
    Slot.of(courtId, start, end);
    MembershipEntitlements.Entitlement entitlement = entitlements.entitlements(memberId);
    return pricing.quote(
        rules.basePrice(),
        start,
        rules.zone(),
        entitlement.tier(),
        entitlement.discountPercent(),
        false,
        false);
  }

  /** A day of slot options. */
  public record CourtDay(
      CourtId courtId,
      String courtName,
      String timezone,
      LocalDate date,
      LocalTime opensAt,
      LocalTime closesAt,
      List<SlotOption> slots) {}

  /** One slot and its state. */
  public record SlotOption(Slot slot, String status, PriceBreakdown price) {

    public Money amount() {
      return price == null ? Money.ZERO : price.finalAmount();
    }
  }
}
