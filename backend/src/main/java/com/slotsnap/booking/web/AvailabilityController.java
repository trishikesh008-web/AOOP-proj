package com.slotsnap.booking.web;

import com.slotsnap.booking.app.AvailabilityService;
import com.slotsnap.booking.domain.pricing.PriceBreakdown;
import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.web.NotFoundException;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Court availability calendar and price preview. */
@RestController
@RequestMapping("/api")
public class AvailabilityController {

  private final AvailabilityService availability;

  public AvailabilityController(AvailabilityService availability) {
    this.availability = availability;
  }

  @GetMapping("/courts/{courtId}/availability")
  public AvailabilityService.CourtDay availability(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable String courtId,
      @RequestParam(required = false) String date) {
    LocalDate day = date == null ? LocalDate.now() : LocalDate.parse(date);
    return availability.availability(
        CourtId.parse(courtId), day, user.memberId() == null ? null : MemberId.of(user.memberId()));
  }

  @GetMapping("/pricing/preview")
  public PriceBreakdown preview(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam String courtId,
      @RequestParam String start,
      @RequestParam String end) {
    if (user.memberId() == null) {
      throw new NotFoundException("MEMBER_NOT_FOUND", "This account has no member profile");
    }
    return availability.preview(
        CourtId.parse(courtId),
        Instant.parse(start),
        Instant.parse(end),
        MemberId.of(user.memberId()));
  }
}
