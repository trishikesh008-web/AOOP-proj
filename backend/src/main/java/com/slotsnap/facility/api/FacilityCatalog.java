package com.slotsnap.facility.api;

import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.FacilityId;
import com.slotsnap.shared.domain.TrainerId;
import com.slotsnap.shared.domain.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Published interface: the only way other contexts read facility data. */
public interface FacilityCatalog {

  CourtRules courtRules(CourtId courtId);

  ClassSnapshot fitnessClass(ClassId classId);

  List<FacilitySnapshot> facilities();

  List<CourtSnapshot> courts();

  List<CourtSnapshot> courtsOf(FacilityId facilityId);

  List<ClassSnapshot> classes(
      Instant from, Instant to, String sport, FacilityId facilityId, boolean onlyAvailable);

  List<TrainerSnapshot> trainers();

  /** All trainers, including inactive ones, for admin and roster screens. */
  List<TrainerSnapshot> allTrainers();

  Optional<TrainerId> trainerOfUser(UserId userId);

  TrainerSnapshot trainer(TrainerId trainerId);

  /** True when the trainer published an availability window covering the whole session. */
  boolean trainerAvailable(TrainerId trainerId, Instant start, Instant end);
}
