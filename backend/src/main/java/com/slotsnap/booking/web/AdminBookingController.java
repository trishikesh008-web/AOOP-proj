package com.slotsnap.booking.web;

import com.slotsnap.booking.api.BookingView;
import com.slotsnap.booking.app.BookingService;
import com.slotsnap.booking.domain.BookingStatus;
import com.slotsnap.shared.domain.BookingId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin booking oversight: search, inspect and override. */
@RestController
@RequestMapping("/api/admin/bookings")
public class AdminBookingController {

  private final BookingService bookingService;

  public AdminBookingController(BookingService bookingService) {
    this.bookingService = bookingService;
  }

  @GetMapping
  public Page<BookingView> list(
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size) {
    List<BookingStatus> statuses =
        status == null || status.isBlank()
            ? List.of()
            : Arrays.stream(status.split(","))
                .map(String::trim)
                .map(BookingStatus::valueOf)
                .toList();
    return bookingService.adminList(
        statuses, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))));
  }

  @PostMapping("/{id}/cancel")
  public Map<String, Object> cancel(
      @PathVariable String id, @Valid @RequestBody CancelRequest request) {
    BookingView view = bookingService.adminCancel(BookingId.parse(id), request.reason());
    return Map.of("id", view.id().value(), "status", view.status());
  }

  /** Admin cancellation payload. */
  public record CancelRequest(@NotBlank String reason) {}
}
