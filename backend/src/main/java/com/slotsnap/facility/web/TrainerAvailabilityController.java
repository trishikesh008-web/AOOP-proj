package com.slotsnap.facility.web;

import com.slotsnap.facility.api.FacilityCatalog;
import com.slotsnap.facility.api.TrainerSnapshot;
import com.slotsnap.facility.app.FacilityAdminService;
import com.slotsnap.facility.infra.TrainerAvailabilityEntity;
import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.shared.domain.TrainerId;
import com.slotsnap.shared.domain.UserId;
import com.slotsnap.shared.web.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Trainer self-service: profile and availability windows. */
@RestController
@RequestMapping("/api/trainer")
public class TrainerAvailabilityController {

  private final FacilityCatalog catalog;
  private final FacilityAdminService admin;

  public TrainerAvailabilityController(FacilityCatalog catalog, FacilityAdminService admin) {
    this.catalog = catalog;
    this.admin = admin;
  }

  @GetMapping("/me")
  public TrainerSnapshot me(@AuthenticationPrincipal CurrentUser user) {
    TrainerId trainer =
        catalog
            .trainerOfUser(UserId.of(user.userId()))
            .orElseThrow(
                () ->
                    new NotFoundException(
                        "TRAINER_NOT_FOUND", "No trainer profile for this account"));
    return catalog.trainer(trainer);
  }

  @GetMapping("/availability")
  public List<Map<String, Object>> availability(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam(defaultValue = "2026-01-01T00:00:00Z") String from) {
    TrainerId trainer = requireTrainer(user);
    return admin.availability(trainer.value(), Instant.parse(from)).stream()
        .map(
            (TrainerAvailabilityEntity a) ->
                Map.<String, Object>of(
                    "id", a.getId(), "startsAt", a.getStartsAt(), "endsAt", a.getEndsAt()))
        .toList();
  }

  @PostMapping("/availability")
  public Map<String, Object> addAvailability(
      @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody AvailabilityRequest request) {
    TrainerId trainer = requireTrainer(user);
    TrainerAvailabilityEntity entity =
        admin.addAvailability(trainer.value(), request.startsAt(), request.endsAt());
    return Map.of("id", entity.getId());
  }

  private TrainerId requireTrainer(CurrentUser user) {
    return catalog
        .trainerOfUser(UserId.of(user.userId()))
        .orElseThrow(
            () ->
                new NotFoundException("TRAINER_NOT_FOUND", "No trainer profile for this account"));
  }

  /** Availability payload. */
  public record AvailabilityRequest(@NotNull Instant startsAt, @NotNull Instant endsAt) {}
}
