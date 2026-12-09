package com.slotsnap.facility.app;

import com.slotsnap.facility.api.ClassSnapshot;
import com.slotsnap.facility.domain.ClassStatus;
import com.slotsnap.facility.domain.Sport;
import com.slotsnap.facility.domain.events.ClassCancelled;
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
import com.slotsnap.shared.domain.TrainerId;
import com.slotsnap.shared.outbox.OutboxWriter;
import com.slotsnap.shared.web.NotFoundException;
import com.slotsnap.shared.web.UnprocessableRequestException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin CRUD for facilities, courts, maintenance blocks, trainers and classes. */
@Service
public class FacilityAdminService {

  private final FacilityRepository facilities;
  private final CourtRepository courts;
  private final MaintenanceBlockRepository maintenance;
  private final FitnessClassRepository classes;
  private final TrainerRepository trainers;
  private final TrainerAvailabilityRepository availability;
  private final FacilityCatalogService catalog;
  private final OutboxWriter outbox;

  public FacilityAdminService(
      FacilityRepository facilities,
      CourtRepository courts,
      MaintenanceBlockRepository maintenance,
      FitnessClassRepository classes,
      TrainerRepository trainers,
      TrainerAvailabilityRepository availability,
      FacilityCatalogService catalog,
      OutboxWriter outbox) {
    this.facilities = facilities;
    this.courts = courts;
    this.maintenance = maintenance;
    this.classes = classes;
    this.trainers = trainers;
    this.availability = availability;
    this.catalog = catalog;
    this.outbox = outbox;
  }

  @Transactional
  public FacilityEntity createFacility(
      String name,
      String address,
      String city,
      String timezone,
      LocalTime opens,
      LocalTime closes) {
    FacilityEntity facility = new FacilityEntity();
    facility.setName(name);
    facility.setAddress(address);
    facility.setCity(city);
    facility.setTimezone(timezone);
    facility.setOpensAt(opens);
    facility.setClosesAt(closes);
    return facilities.save(facility);
  }

  @Transactional
  public FacilityEntity updateFacility(
      UUID id,
      String name,
      String address,
      String city,
      String timezone,
      LocalTime opens,
      LocalTime closes,
      boolean active) {
    FacilityEntity facility = requireFacility(id);
    facility.setName(name);
    facility.setAddress(address);
    facility.setCity(city);
    facility.setTimezone(timezone);
    facility.setOpensAt(opens);
    facility.setClosesAt(closes);
    facility.setActive(active);
    return facilities.save(facility);
  }

  @Transactional
  public CourtEntity createCourt(UUID facilityId, String name, Sport sport, BigDecimal basePrice) {
    requireFacility(facilityId);
    CourtEntity court = new CourtEntity();
    court.setFacilityId(facilityId);
    court.setName(name);
    court.setSport(sport);
    court.setBasePrice(basePrice);
    return courts.save(court);
  }

  @Transactional
  public CourtEntity updateCourt(
      UUID id, String name, Sport sport, BigDecimal basePrice, boolean active) {
    CourtEntity court =
        courts
            .findById(id)
            .orElseThrow(() -> new NotFoundException("COURT_NOT_FOUND", "Court not found"));
    court.setName(name);
    court.setSport(sport);
    court.setBasePrice(basePrice);
    court.setActive(active);
    return courts.save(court);
  }

  @Transactional
  public MaintenanceBlockEntity addMaintenance(
      UUID courtId, Instant startsAt, Instant endsAt, String reason) {
    if (!endsAt.isAfter(startsAt)) {
      throw new UnprocessableRequestException(
          "MAINTENANCE_PERIOD_INVALID", "Maintenance must end after it starts");
    }
    courts
        .findById(courtId)
        .orElseThrow(() -> new NotFoundException("COURT_NOT_FOUND", "Court not found"));
    MaintenanceBlockEntity block = new MaintenanceBlockEntity();
    block.setCourtId(courtId);
    block.setStartsAt(startsAt);
    block.setEndsAt(endsAt);
    block.setReason(reason);
    return maintenance.save(block);
  }

  @Transactional
  public void deleteMaintenance(UUID id) {
    if (!maintenance.existsById(id)) {
      throw new NotFoundException("MAINTENANCE_NOT_FOUND", "Maintenance block not found");
    }
    maintenance.deleteById(id);
  }

  @Transactional
  public FitnessClassEntity createClass(
      UUID facilityId,
      UUID courtId,
      UUID trainerId,
      String title,
      String description,
      Sport sport,
      Instant startsAt,
      Instant endsAt,
      int capacity,
      BigDecimal basePrice) {
    requireFacility(facilityId);
    if (!endsAt.isAfter(startsAt)) {
      throw new UnprocessableRequestException(
          "CLASS_PERIOD_INVALID", "Class must end after it starts");
    }
    if (capacity <= 0) {
      throw new UnprocessableRequestException(
          "CLASS_CAPACITY_INVALID", "Capacity must be positive");
    }
    if (courtId != null) {
      CourtEntity court =
          courts
              .findById(courtId)
              .orElseThrow(() -> new NotFoundException("COURT_NOT_FOUND", "Court not found"));
      if (!court.getFacilityId().equals(facilityId)) {
        throw new UnprocessableRequestException(
            "COURT_FACILITY_MISMATCH", "Court does not belong to the selected facility");
      }
    }
    if (trainerId != null && !trainers.existsById(trainerId)) {
      throw new NotFoundException("TRAINER_NOT_FOUND", "Trainer not found");
    }
    FitnessClassEntity entity = new FitnessClassEntity();
    entity.setFacilityId(facilityId);
    entity.setCourtId(courtId);
    entity.setTrainerId(trainerId);
    entity.setTitle(title);
    entity.setDescription(description);
    entity.setSport(sport);
    entity.setStartsAt(startsAt);
    entity.setEndsAt(endsAt);
    entity.setCapacity(capacity);
    entity.setBasePrice(basePrice);
    entity.setStatus(ClassStatus.SCHEDULED);
    return classes.save(entity);
  }

  @Transactional
  public FitnessClassEntity updateClass(
      UUID id,
      String title,
      String description,
      int capacity,
      BigDecimal basePrice,
      Instant startsAt,
      Instant endsAt) {
    FitnessClassEntity entity = requireClass(id);
    if (capacity < entity.getSeatsTaken()) {
      throw new UnprocessableRequestException(
          "CAPACITY_BELOW_ATTENDANCE",
          "Capacity cannot be lower than the " + entity.getSeatsTaken() + " seats already taken");
    }
    if (!endsAt.isAfter(startsAt)) {
      throw new UnprocessableRequestException(
          "CLASS_PERIOD_INVALID", "Class must end after it starts");
    }
    entity.setTitle(title);
    entity.setDescription(description);
    entity.setCapacity(capacity);
    entity.setBasePrice(basePrice);
    entity.setStartsAt(startsAt);
    entity.setEndsAt(endsAt);
    return classes.save(entity);
  }

  /** Cancels a class and publishes the event that drives refunds and notifications. */
  @Transactional
  public FitnessClassEntity cancelClass(UUID id) {
    FitnessClassEntity entity = requireClass(id);
    if (entity.getStatus() == ClassStatus.CANCELLED) {
      return entity;
    }
    entity.setStatus(ClassStatus.CANCELLED);
    classes.save(entity);
    outbox.append(
        ClassCancelled.now(ClassId.of(entity.getId()), entity.getTitle(), entity.getStartsAt()),
        "class",
        entity.getId());
    return entity;
  }

  @Transactional
  public TrainerEntity createTrainer(
      String displayName, String bio, Sport sport, BigDecimal hourlyRate, UUID userId) {
    TrainerEntity trainer = new TrainerEntity();
    trainer.setDisplayName(displayName);
    trainer.setBio(bio);
    trainer.setSport(sport);
    trainer.setHourlyRate(hourlyRate);
    trainer.setUserId(userId);
    return trainers.save(trainer);
  }

  @Transactional
  public TrainerEntity updateTrainer(
      UUID id, String displayName, String bio, Sport sport, BigDecimal hourlyRate, boolean active) {
    TrainerEntity trainer = requireTrainer(id);
    trainer.setDisplayName(displayName);
    trainer.setBio(bio);
    trainer.setSport(sport);
    trainer.setHourlyRate(hourlyRate);
    trainer.setActive(active);
    return trainers.save(trainer);
  }

  /** Trainer (or admin) publishes an availability window for personal sessions. */
  @Transactional
  public TrainerAvailabilityEntity addAvailability(
      UUID trainerId, Instant startsAt, Instant endsAt) {
    requireTrainer(trainerId);
    if (!endsAt.isAfter(startsAt)) {
      throw new UnprocessableRequestException(
          "AVAILABILITY_PERIOD_INVALID", "Availability must end after it starts");
    }
    TrainerAvailabilityEntity entity = new TrainerAvailabilityEntity();
    entity.setTrainerId(trainerId);
    entity.setStartsAt(startsAt);
    entity.setEndsAt(endsAt);
    return availability.save(entity);
  }

  public List<TrainerAvailabilityEntity> availability(UUID trainerId, Instant from) {
    return availability.findByTrainerIdAndStartsAtAfterOrderByStartsAt(trainerId, from);
  }

  public List<TrainerEntity> allTrainers() {
    return trainers.findAll();
  }

  public List<FitnessClassEntity> classesBetween(Instant from, Instant to) {
    return classes.findByStartsAtBetweenAndStatusOrderByStartsAt(from, to, ClassStatus.SCHEDULED);
  }

  public List<ClassSnapshot> classSnapshots(
      Instant from, Instant to, UUID facilityId, String sport) {
    return catalog.classes(
        from, to, sport, facilityId == null ? null : FacilityId.of(facilityId), false);
  }

  public ZoneId zoneOf(FacilityId facilityId) {
    return ZoneId.of(requireFacility(facilityId.value()).getTimezone());
  }

  public CourtId courtIdOf(UUID courtId) {
    return CourtId.of(courtId);
  }

  public TrainerId trainerIdOf(UUID trainerId) {
    return TrainerId.of(trainerId);
  }

  private FacilityEntity requireFacility(UUID id) {
    return facilities
        .findById(id)
        .orElseThrow(() -> new NotFoundException("FACILITY_NOT_FOUND", "Facility not found"));
  }

  private FitnessClassEntity requireClass(UUID id) {
    return classes
        .findById(id)
        .orElseThrow(() -> new NotFoundException("CLASS_NOT_FOUND", "Class not found"));
  }

  private TrainerEntity requireTrainer(UUID id) {
    return trainers
        .findById(id)
        .orElseThrow(() -> new NotFoundException("TRAINER_NOT_FOUND", "Trainer not found"));
  }
}
