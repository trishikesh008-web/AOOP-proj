package com.slotsnap.facility.web;

import com.slotsnap.facility.api.ClassSnapshot;
import com.slotsnap.facility.app.FacilityAdminService;
import com.slotsnap.facility.domain.Sport;
import com.slotsnap.facility.infra.CourtEntity;
import com.slotsnap.facility.infra.FacilityEntity;
import com.slotsnap.facility.infra.FitnessClassEntity;
import com.slotsnap.facility.infra.MaintenanceBlockEntity;
import com.slotsnap.facility.infra.TrainerEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin CRUD for the facility context. */
@RestController
@RequestMapping("/api/admin")
public class AdminFacilityController {

  private final FacilityAdminService admin;

  public AdminFacilityController(FacilityAdminService admin) {
    this.admin = admin;
  }

  @PostMapping("/facilities")
  public Map<String, Object> createFacility(@Valid @RequestBody FacilityRequest request) {
    FacilityEntity facility =
        admin.createFacility(
            request.name(),
            request.address(),
            request.city(),
            request.timezone(),
            LocalTime.parse(request.opensAt()),
            LocalTime.parse(request.closesAt()));
    return Map.of("id", facility.getId(), "name", facility.getName());
  }

  @PutMapping("/facilities/{id}")
  public Map<String, Object> updateFacility(
      @PathVariable UUID id, @Valid @RequestBody FacilityUpdateRequest request) {
    FacilityEntity facility =
        admin.updateFacility(
            id,
            request.name(),
            request.address(),
            request.city(),
            request.timezone(),
            LocalTime.parse(request.opensAt()),
            LocalTime.parse(request.closesAt()),
            request.active());
    return Map.of("id", facility.getId(), "active", facility.isActive());
  }

  @PostMapping("/courts")
  public Map<String, Object> createCourt(@Valid @RequestBody CourtRequest request) {
    CourtEntity court =
        admin.createCourt(
            request.facilityId(),
            request.name(),
            Sport.valueOf(request.sport()),
            request.basePrice());
    return Map.of("id", court.getId(), "name", court.getName());
  }

  @PutMapping("/courts/{id}")
  public Map<String, Object> updateCourt(
      @PathVariable UUID id, @Valid @RequestBody CourtUpdateRequest request) {
    CourtEntity court =
        admin.updateCourt(
            id,
            request.name(),
            Sport.valueOf(request.sport()),
            request.basePrice(),
            request.active());
    return Map.of("id", court.getId(), "basePrice", court.getBasePrice());
  }

  @PostMapping("/maintenance")
  public Map<String, Object> addMaintenance(@Valid @RequestBody MaintenanceRequest request) {
    MaintenanceBlockEntity block =
        admin.addMaintenance(
            request.courtId(), request.startsAt(), request.endsAt(), request.reason());
    return Map.of("id", block.getId());
  }

  @DeleteMapping("/maintenance/{id}")
  public void deleteMaintenance(@PathVariable UUID id) {
    admin.deleteMaintenance(id);
  }

  @GetMapping("/maintenance")
  public List<Map<String, Object>> maintenance(
      @RequestParam UUID courtId,
      @RequestParam(defaultValue = "2026-01-01T00:00:00Z") String from) {
    return admin.availability(courtId, Instant.parse(from)).stream()
        .map(
            a ->
                Map.<String, Object>of(
                    "id", a.getId(), "startsAt", a.getStartsAt(), "endsAt", a.getEndsAt()))
        .toList();
  }

  @GetMapping("/classes")
  public List<ClassSnapshot> classes(
      @RequestParam(defaultValue = "2026-01-01T00:00:00Z") String from,
      @RequestParam(defaultValue = "2027-01-01T00:00:00Z") String to,
      @RequestParam(required = false) UUID facilityId,
      @RequestParam(required = false) String sport) {
    return admin.classSnapshots(Instant.parse(from), Instant.parse(to), facilityId, sport);
  }

  @PostMapping("/classes")
  public Map<String, Object> createClass(@Valid @RequestBody ClassRequest request) {
    FitnessClassEntity entity =
        admin.createClass(
            request.facilityId(),
            request.courtId(),
            request.trainerId(),
            request.title(),
            request.description(),
            Sport.valueOf(request.sport()),
            request.startsAt(),
            request.endsAt(),
            request.capacity(),
            request.basePrice());
    return Map.of("id", entity.getId());
  }

  @PutMapping("/classes/{id}")
  public Map<String, Object> updateClass(
      @PathVariable UUID id, @Valid @RequestBody ClassUpdateRequest request) {
    FitnessClassEntity entity =
        admin.updateClass(
            id,
            request.title(),
            request.description(),
            request.capacity(),
            request.basePrice(),
            request.startsAt(),
            request.endsAt());
    return Map.of("id", entity.getId(), "capacity", entity.getCapacity());
  }

  @PostMapping("/classes/{id}/cancel")
  public Map<String, Object> cancelClass(@PathVariable UUID id) {
    FitnessClassEntity entity = admin.cancelClass(id);
    return Map.of("id", entity.getId(), "status", entity.getStatus().name());
  }

  @PostMapping("/trainers")
  public Map<String, Object> createTrainer(@Valid @RequestBody TrainerRequest request) {
    TrainerEntity trainer =
        admin.createTrainer(
            request.displayName(),
            request.bio(),
            Sport.valueOf(request.sport()),
            request.hourlyRate(),
            request.userId());
    return Map.of("id", trainer.getId());
  }

  @PutMapping("/trainers/{id}")
  public Map<String, Object> updateTrainer(
      @PathVariable UUID id, @Valid @RequestBody TrainerUpdateRequest request) {
    TrainerEntity trainer =
        admin.updateTrainer(
            id,
            request.displayName(),
            request.bio(),
            Sport.valueOf(request.sport()),
            request.hourlyRate(),
            request.active());
    return Map.of("id", trainer.getId(), "active", trainer.isActive());
  }

  @GetMapping("/trainers")
  public List<Map<String, Object>> trainers() {
    return admin.allTrainers().stream()
        .map(
            t ->
                Map.<String, Object>of(
                    "id", t.getId(),
                    "displayName", t.getDisplayName(),
                    "sport", t.getSport().name(),
                    "hourlyRate", t.getHourlyRate(),
                    "active", t.isActive(),
                    "userId", t.getUserId() == null ? "" : t.getUserId()))
        .toList();
  }

  /** Facility create payload. */
  public record FacilityRequest(
      @NotBlank String name,
      @NotBlank String address,
      @NotBlank String city,
      @NotBlank String timezone,
      @NotBlank String opensAt,
      @NotBlank String closesAt) {}

  /** Facility update payload. */
  public record FacilityUpdateRequest(
      @NotBlank String name,
      @NotBlank String address,
      @NotBlank String city,
      @NotBlank String timezone,
      @NotBlank String opensAt,
      @NotBlank String closesAt,
      boolean active) {}

  /** Court create payload. */
  public record CourtRequest(
      @NotNull UUID facilityId,
      @NotBlank String name,
      @NotBlank String sport,
      @NotNull @DecimalMin("0.0") BigDecimal basePrice) {}

  /** Court update payload. */
  public record CourtUpdateRequest(
      @NotBlank String name,
      @NotBlank String sport,
      @NotNull @DecimalMin("0.0") BigDecimal basePrice,
      boolean active) {}

  /** Maintenance block payload. */
  public record MaintenanceRequest(
      @NotNull UUID courtId,
      @NotNull Instant startsAt,
      @NotNull Instant endsAt,
      @NotBlank String reason) {}

  /** Class create payload. */
  public record ClassRequest(
      @NotNull UUID facilityId,
      UUID courtId,
      UUID trainerId,
      @NotBlank String title,
      String description,
      @NotBlank String sport,
      @NotNull Instant startsAt,
      @NotNull Instant endsAt,
      @Min(1) int capacity,
      @NotNull @DecimalMin("0.0") BigDecimal basePrice) {}

  /** Class update payload. */
  public record ClassUpdateRequest(
      @NotBlank String title,
      String description,
      @Min(1) int capacity,
      @NotNull @DecimalMin("0.0") BigDecimal basePrice,
      @NotNull Instant startsAt,
      @NotNull Instant endsAt) {}

  /** Trainer create payload. */
  public record TrainerRequest(
      @NotBlank String displayName,
      String bio,
      @NotBlank String sport,
      @NotNull @DecimalMin("0.0") BigDecimal hourlyRate,
      UUID userId) {}

  /** Trainer update payload. */
  public record TrainerUpdateRequest(
      @NotBlank String displayName,
      String bio,
      @NotBlank String sport,
      @NotNull @DecimalMin("0.0") BigDecimal hourlyRate,
      boolean active) {}
}
