package com.slotsnap.facility.app;

import com.slotsnap.facility.api.ClassSeats;
import com.slotsnap.facility.api.ClassSnapshot;
import com.slotsnap.facility.api.CourtRules;
import com.slotsnap.facility.api.CourtSnapshot;
import com.slotsnap.facility.api.FacilityCatalog;
import com.slotsnap.facility.api.FacilitySnapshot;
import com.slotsnap.facility.api.MaintenanceWindow;
import com.slotsnap.facility.api.TrainerSnapshot;
import com.slotsnap.facility.domain.ClassStatus;
import com.slotsnap.facility.domain.Sport;
import com.slotsnap.facility.infra.CourtEntity;
import com.slotsnap.facility.infra.CourtRepository;
import com.slotsnap.facility.infra.FacilityEntity;
import com.slotsnap.facility.infra.FacilityRepository;
import com.slotsnap.facility.infra.FitnessClassEntity;
import com.slotsnap.facility.infra.FitnessClassRepository;
import com.slotsnap.facility.infra.MaintenanceBlockEntity;
import com.slotsnap.facility.infra.MaintenanceBlockRepository;
import com.slotsnap.facility.infra.TrainerAvailabilityEntity;
import com.slotsnap.facility.infra.TrainerAvailabilityRepository;
import com.slotsnap.facility.infra.TrainerEntity;
import com.slotsnap.facility.infra.TrainerRepository;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.FacilityId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TrainerId;
import com.slotsnap.shared.domain.UserId;
import com.slotsnap.shared.web.NotFoundException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read model + atomic seat operations for the facility context. */
@Service
public class FacilityCatalogService implements FacilityCatalog, ClassSeats {

  private final FacilityRepository facilities;
  private final CourtRepository courts;
  private final MaintenanceBlockRepository maintenance;
  private final FitnessClassRepository classes;
  private final TrainerRepository trainers;
  private final TrainerAvailabilityRepository trainerAvailability;
  private final JdbcTemplate jdbc;

  public FacilityCatalogService(
      FacilityRepository facilities,
      CourtRepository courts,
      MaintenanceBlockRepository maintenance,
      FitnessClassRepository classes,
      TrainerRepository trainers,
      TrainerAvailabilityRepository trainerAvailability,
      JdbcTemplate jdbc) {
    this.facilities = facilities;
    this.courts = courts;
    this.maintenance = maintenance;
    this.classes = classes;
    this.trainers = trainers;
    this.trainerAvailability = trainerAvailability;
    this.jdbc = jdbc;
  }

  @Override
  public boolean trainerAvailable(TrainerId trainerId, Instant start, Instant end) {
    return trainerAvailability
        .findByTrainerIdAndStartsAtAfterOrderByStartsAt(trainerId.value(), start.minusSeconds(1))
        .stream()
        .anyMatch(
            (TrainerAvailabilityEntity window) ->
                !window.getStartsAt().isAfter(start) && !window.getEndsAt().isBefore(end));
  }

  @Override
  public CourtRules courtRules(CourtId courtId) {
    CourtEntity court = requireCourt(courtId);
    FacilityEntity facility = requireFacility(FacilityId.of(court.getFacilityId()));
    List<MaintenanceWindow> windows =
        maintenance
            .findOverlapping(
                courtId.value(),
                Instant.now().minusSeconds(86_400),
                Instant.now().plusSeconds(86_400 * 365))
            .stream()
            .map(
                (MaintenanceBlockEntity m) ->
                    new MaintenanceWindow(m.getStartsAt(), m.getEndsAt(), m.getReason()))
            .toList();
    return new CourtRules(
        courtId,
        FacilityId.of(facility.getId()),
        court.getName(),
        court.getSport().name(),
        Money.of(court.getBasePrice()),
        ZoneId.of(facility.getTimezone()),
        facility.getOpensAt(),
        facility.getClosesAt(),
        court.isActive(),
        windows);
  }

  @Override
  public ClassSnapshot fitnessClass(ClassId classId) {
    return classes
        .findById(classId.value())
        .map(this::toClassSnapshot)
        .orElseThrow(
            () -> new NotFoundException("CLASS_NOT_FOUND", "Class " + classId + " not found"));
  }

  @Override
  public List<FacilitySnapshot> facilities() {
    return facilities.findAll().stream()
        .filter(FacilityEntity::isActive)
        .sorted(Comparator.comparing(FacilityEntity::getName))
        .map(
            facility ->
                new FacilitySnapshot(
                    FacilityId.of(facility.getId()),
                    facility.getName(),
                    facility.getAddress(),
                    facility.getCity(),
                    facility.getTimezone(),
                    facility.getOpensAt(),
                    facility.getClosesAt(),
                    courts.findByFacilityIdOrderByName(facility.getId()).stream()
                        .map(court -> toCourtSnapshot(court, facility))
                        .toList()))
        .toList();
  }

  @Override
  public List<CourtSnapshot> courts() {
    List<CourtEntity> all = courts.findByActiveTrue();
    Map<UUID, FacilityEntity> byId =
        facilities.findAll().stream()
            .collect(Collectors.toMap(FacilityEntity::getId, Function.identity()));
    return all.stream()
        .map(court -> toCourtSnapshot(court, byId.get(court.getFacilityId())))
        .filter(java.util.Objects::nonNull)
        .sorted(
            Comparator.comparing(CourtSnapshot::facilityName).thenComparing(CourtSnapshot::name))
        .toList();
  }

  @Override
  public List<CourtSnapshot> courtsOf(FacilityId facilityId) {
    FacilityEntity facility = requireFacility(facilityId);
    return courts.findByFacilityIdOrderByName(facilityId.value()).stream()
        .map(court -> toCourtSnapshot(court, facility))
        .toList();
  }

  @Override
  public List<ClassSnapshot> classes(
      Instant from, Instant to, String sport, FacilityId facilityId, boolean onlyAvailable) {
    List<FitnessClassEntity> found =
        classes.findByStartsAtBetweenAndStatusOrderByStartsAt(from, to, ClassStatus.SCHEDULED);
    return found.stream()
        .filter(c -> facilityId == null || c.getFacilityId().equals(facilityId.value()))
        .filter(c -> sport == null || c.getSport().name().equalsIgnoreCase(sport))
        .filter(c -> !onlyAvailable || c.getSeatsTaken() < c.getCapacity())
        .map(this::toClassSnapshot)
        .toList();
  }

  @Override
  public List<TrainerSnapshot> trainers() {
    return trainers.findByActiveTrueOrderByDisplayName().stream()
        .map(this::toTrainerSnapshot)
        .toList();
  }

  @Override
  public List<TrainerSnapshot> allTrainers() {
    return trainers.findAll().stream()
        .sorted(Comparator.comparing(TrainerEntity::getDisplayName))
        .map(this::toTrainerSnapshot)
        .toList();
  }

  @Override
  public Optional<TrainerId> trainerOfUser(UserId userId) {
    return trainers.findByUserId(userId.value()).map(t -> TrainerId.of(t.getId()));
  }

  @Override
  public TrainerSnapshot trainer(TrainerId trainerId) {
    return trainers
        .findById(trainerId.value())
        .map(this::toTrainerSnapshot)
        .orElseThrow(
            () ->
                new NotFoundException("TRAINER_NOT_FOUND", "Trainer " + trainerId + " not found"));
  }

  @Override
  @Transactional
  public boolean claim(ClassId classId) {
    int updated =
        jdbc.update(
            "update fitness_class set seats_taken = seats_taken + 1, version = version + 1 "
                + "where id = ? and status = 'SCHEDULED' and seats_taken < capacity",
            classId.value());
    return updated == 1;
  }

  @Override
  @Transactional
  public void release(ClassId classId) {
    jdbc.update(
        "update fitness_class set seats_taken = greatest(seats_taken - 1, 0), version = version + 1 "
            + "where id = ?",
        classId.value());
  }

  private CourtEntity requireCourt(CourtId courtId) {
    return courts
        .findById(courtId.value())
        .orElseThrow(
            () -> new NotFoundException("COURT_NOT_FOUND", "Court " + courtId + " not found"));
  }

  private FacilityEntity requireFacility(FacilityId facilityId) {
    return facilities
        .findById(facilityId.value())
        .orElseThrow(
            () ->
                new NotFoundException(
                    "FACILITY_NOT_FOUND", "Facility " + facilityId + " not found"));
  }

  private CourtSnapshot toCourtSnapshot(CourtEntity court, FacilityEntity facility) {
    if (facility == null) {
      return null;
    }
    return new CourtSnapshot(
        CourtId.of(court.getId()),
        FacilityId.of(court.getFacilityId()),
        court.getName(),
        court.getSport().name(),
        Money.of(court.getBasePrice()),
        court.isActive(),
        facility.getName(),
        ZoneId.of(facility.getTimezone()),
        facility.getOpensAt(),
        facility.getClosesAt());
  }

  private ClassSnapshot toClassSnapshot(FitnessClassEntity entity) {
    FacilityEntity facility = facilities.findById(entity.getFacilityId()).orElse(null);
    String trainerName =
        entity.getTrainerId() == null
            ? null
            : trainers
                .findById(entity.getTrainerId())
                .map(TrainerEntity::getDisplayName)
                .orElse(null);
    return new ClassSnapshot(
        ClassId.of(entity.getId()),
        FacilityId.of(entity.getFacilityId()),
        entity.getCourtId() == null ? null : CourtId.of(entity.getCourtId()),
        entity.getTrainerId() == null ? null : TrainerId.of(entity.getTrainerId()),
        trainerName,
        entity.getTitle(),
        entity.getSport().name(),
        entity.getStartsAt(),
        entity.getEndsAt(),
        entity.getCapacity(),
        entity.getSeatsTaken(),
        Money.of(entity.getBasePrice()),
        entity.getStatus().name(),
        facility == null ? "" : facility.getName(),
        facility == null ? ZoneId.of("Asia/Kolkata") : ZoneId.of(facility.getTimezone()));
  }

  private TrainerSnapshot toTrainerSnapshot(TrainerEntity entity) {
    return new TrainerSnapshot(
        TrainerId.of(entity.getId()),
        entity.getDisplayName(),
        entity.getBio(),
        entity.getSport().name(),
        Money.of(entity.getHourlyRate()),
        entity.isActive(),
        entity.getUserId() != null);
  }

  /** Used by the admin service to resolve sports consistently. */
  public static Sport parseSport(String value) {
    try {
      return Sport.valueOf(value.trim().toUpperCase());
    } catch (RuntimeException ex) {
      throw new IllegalArgumentException("Unknown sport: " + value);
    }
  }
}
