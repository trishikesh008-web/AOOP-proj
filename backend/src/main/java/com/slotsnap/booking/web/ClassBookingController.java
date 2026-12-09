package com.slotsnap.booking.web;

import com.slotsnap.booking.app.ClassBookingService;
import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.web.NotFoundException;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Class joining, waitlist position and leaving the waitlist. */
@RestController
@RequestMapping("/api")
public class ClassBookingController {

  private final ClassBookingService classBooking;

  public ClassBookingController(ClassBookingService classBooking) {
    this.classBooking = classBooking;
  }

  @PostMapping("/classes/{classId}/join")
  public ClassBookingService.JoinResult join(
      @AuthenticationPrincipal CurrentUser user, @PathVariable String classId) {
    return classBooking.join(memberId(user), ClassId.parse(classId));
  }

  @GetMapping("/classes/{classId}/waitlist/me")
  public ClassBookingService.WaitlistStatus myStatus(
      @AuthenticationPrincipal CurrentUser user, @PathVariable String classId) {
    return classBooking.status(memberId(user), ClassId.parse(classId));
  }

  @DeleteMapping("/classes/{classId}/waitlist")
  public ResponseEntity<Void> leave(
      @AuthenticationPrincipal CurrentUser user, @PathVariable String classId) {
    classBooking.leave(memberId(user), ClassId.parse(classId));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/waitlist")
  public List<ClassBookingService.WaitlistStatus> myWaitlists(
      @AuthenticationPrincipal CurrentUser user) {
    return classBooking.myWaitlists(memberId(user));
  }

  private MemberId memberId(CurrentUser user) {
    if (user.memberId() == null) {
      throw new NotFoundException("MEMBER_NOT_FOUND", "This account has no member profile");
    }
    return MemberId.of(user.memberId());
  }
}
