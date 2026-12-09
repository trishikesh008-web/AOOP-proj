package com.slotsnap.booking.web;

import com.slotsnap.booking.api.BookingView;
import com.slotsnap.booking.api.CancellationQuote;
import com.slotsnap.booking.app.BookingService;
import com.slotsnap.booking.domain.BookingStatus;
import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.TrainerId;
import com.slotsnap.shared.web.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Member booking endpoints: create, list, quote cancellation, cancel and reschedule. */
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

  private final BookingService bookingService;

  public BookingController(BookingService bookingService) {
    this.bookingService = bookingService;
  }

  @PostMapping
  @org.springframework.web.bind.annotation.ResponseStatus(
      org.springframework.http.HttpStatus.CREATED)
  public BookingView bookCourt(
      @AuthenticationPrincipal CurrentUser user,
      @Valid @RequestBody CourtBookingRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return bookingService.createCourtBooking(
        memberId(user),
        CourtId.of(request.courtId()),
        request.start(),
        request.end(),
        idempotencyKey);
  }

  @PostMapping("/pt")
  @org.springframework.web.bind.annotation.ResponseStatus(
      org.springframework.http.HttpStatus.CREATED)
  public BookingView bookTrainer(
      @AuthenticationPrincipal CurrentUser user,
      @Valid @RequestBody TrainerBookingRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return bookingService.createTrainerSession(
        memberId(user), TrainerId.of(request.trainerId()), request.start(), idempotencyKey);
  }

  @GetMapping
  public Page<BookingView> list(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    List<BookingStatus> statuses =
        status == null || status.isBlank()
            ? List.of()
            : Arrays.stream(status.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(BookingStatus::valueOf)
                .toList();
    return bookingService.list(
        memberId(user),
        statuses,
        PageRequest.of(
            Math.max(0, page),
            Math.min(100, Math.max(1, size)),
            Sort.by("slotStart").descending()));
  }

  @GetMapping("/{id}")
  public BookingView get(@AuthenticationPrincipal CurrentUser user, @PathVariable String id) {
    return bookingService.get(BookingId.parse(id), memberId(user), false);
  }

  @GetMapping("/{id}/cancellation-quote")
  public CancellationQuote quote(
      @AuthenticationPrincipal CurrentUser user, @PathVariable String id) {
    return bookingService.quoteCancellation(BookingId.parse(id), memberId(user));
  }

  @PostMapping("/{id}/cancel")
  public BookingView cancel(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable String id,
      @RequestBody(required = false) CancelRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return bookingService.cancel(
        BookingId.parse(id), memberId(user), request == null ? null : request.reason());
  }

  @PostMapping("/{id}/reschedule")
  public BookingView reschedule(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable String id,
      @Valid @RequestBody RescheduleRequest request) {
    BookingId bookingId = BookingId.parse(id);
    if (request.classId() != null) {
      return bookingService.rescheduleClass(
          bookingId, memberId(user), ClassId.of(request.classId()));
    }
    return bookingService.rescheduleCourt(
        bookingId, memberId(user), request.start(), request.end());
  }

  private MemberId memberId(CurrentUser user) {
    if (user.memberId() == null) {
      throw new NotFoundException("MEMBER_NOT_FOUND", "This account has no member profile");
    }
    return MemberId.of(user.memberId());
  }

  /** Court booking payload. */
  public record CourtBookingRequest(
      @NotNull java.util.UUID courtId, @NotNull Instant start, @NotNull Instant end) {}

  /** Personal-training payload. */
  public record TrainerBookingRequest(@NotNull java.util.UUID trainerId, @NotNull Instant start) {}

  /** Cancellation payload. */
  public record CancelRequest(@NotBlank String reason) {}

  /** Reschedule payload: either a new court window or a target class. */
  public record RescheduleRequest(Instant start, Instant end, java.util.UUID classId) {}
}
