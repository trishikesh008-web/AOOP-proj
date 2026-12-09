package com.slotsnap.booking.web;

import com.slotsnap.booking.app.RosterService;
import com.slotsnap.facility.api.FacilityCatalog;
import com.slotsnap.identity.domain.Role;
import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.TrainerId;
import com.slotsnap.shared.domain.UserId;
import com.slotsnap.shared.web.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Trainer endpoints: schedule, roster and attendance marking. */
@RestController
@RequestMapping("/api/trainer")
public class TrainerRosterController {

  private final RosterService rosterService;
  private final FacilityCatalog facility;

  public TrainerRosterController(RosterService rosterService, FacilityCatalog facility) {
    this.rosterService = rosterService;
    this.facility = facility;
  }

  @GetMapping("/classes")
  public List<RosterService.TrainerClass> classes(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    Instant start = from == null ? RosterService.defaultFrom() : Instant.parse(from);
    Instant end = to == null ? RosterService.defaultTo() : Instant.parse(to);
    return rosterService.schedule(requireTrainer(user), start, end);
  }

  @GetMapping("/classes/{classId}/roster")
  public List<RosterService.RosterEntry> roster(
      @AuthenticationPrincipal CurrentUser user, @PathVariable String classId) {
    return rosterService.roster(
        ClassId.parse(classId), trainerIdOrNull(user), user.role() == Role.ADMIN);
  }

  @PostMapping("/classes/{classId}/attendance")
  public void mark(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable String classId,
      @Valid @RequestBody AttendanceRequest request) {
    rosterService.mark(
        ClassId.parse(classId),
        request.memberId(),
        request.status(),
        trainerIdOrNull(user),
        user.role() == Role.ADMIN,
        user.userId());
  }

  private TrainerId requireTrainer(CurrentUser user) {
    TrainerId trainerId = trainerIdOrNull(user);
    if (trainerId == null) {
      throw new NotFoundException("TRAINER_NOT_FOUND", "No trainer profile for this account");
    }
    return trainerId;
  }

  private TrainerId trainerIdOrNull(CurrentUser user) {
    return facility.trainerOfUser(UserId.of(user.userId())).orElse(null);
  }

  /** Attendance payload. */
  public record AttendanceRequest(@NotNull UUID memberId, @NotBlank String status) {}
}
