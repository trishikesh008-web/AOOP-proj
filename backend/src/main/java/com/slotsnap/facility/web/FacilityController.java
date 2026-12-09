package com.slotsnap.facility.web;

import com.slotsnap.facility.api.ClassSnapshot;
import com.slotsnap.facility.api.FacilityCatalog;
import com.slotsnap.facility.api.FacilitySnapshot;
import com.slotsnap.facility.api.TrainerSnapshot;
import com.slotsnap.facility.app.FacilityAdminService;
import com.slotsnap.facility.domain.Sport;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public catalogue: facilities with courts, classes (calendar) and trainers. */
@RestController
@RequestMapping("/api")
public class FacilityController {

  private final FacilityCatalog catalog;
  private final FacilityAdminService admin;

  public FacilityController(FacilityCatalog catalog, FacilityAdminService admin) {
    this.catalog = catalog;
    this.admin = admin;
  }

  @GetMapping("/facilities")
  public List<Map<String, Object>> facilities(
      @RequestParam(required = false) String sport, @RequestParam(required = false) String q) {
    return catalog.facilities().stream()
        .map(
            (FacilitySnapshot facility) -> {
              var courts =
                  facility.courts().stream()
                      .filter(c -> sport == null || c.sport().equalsIgnoreCase(sport))
                      .filter(
                          c ->
                              q == null
                                  || c.name().toLowerCase().contains(q.toLowerCase())
                                  || facility.name().toLowerCase().contains(q.toLowerCase()))
                      .toList();
              Map<String, Object> view = new LinkedHashMap<>();
              view.put("id", facility.id().value());
              view.put("name", facility.name());
              view.put("address", facility.address());
              view.put("city", facility.city());
              view.put("timezone", facility.timezone());
              view.put("opensAt", facility.opensAt().toString());
              view.put("closesAt", facility.closesAt().toString());
              view.put("courts", courts);
              return view;
            })
        .filter(view -> !((List<?>) view.get("courts")).isEmpty())
        .toList();
  }

  @GetMapping("/classes")
  public List<ClassSnapshot> classes(
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String sport,
      @RequestParam(required = false) UUID facilityId,
      @RequestParam(defaultValue = "false") boolean availableOnly) {
    Instant start =
        from == null ? Instant.now().truncatedTo(ChronoUnit.DAYS) : Instant.parse(normalise(from));
    Instant end = to == null ? start.plus(14, ChronoUnit.DAYS) : Instant.parse(normalise(to));
    return admin.classSnapshots(start, end, facilityId, sport).stream()
        .filter(c -> !availableOnly || c.seatsAvailable() > 0)
        .toList();
  }

  @GetMapping("/trainers")
  public List<Map<String, Object>> trainers(@RequestParam(required = false) String sport) {
    return catalog.trainers().stream()
        .filter(t -> sport == null || t.sport().equalsIgnoreCase(sport))
        .map(FacilityController::trainerView)
        .toList();
  }

  /** Every trainer, active or not, for roster and admin pickers. */
  @GetMapping("/trainers/all")
  public List<Map<String, Object>> allTrainers() {
    return catalog.allTrainers().stream().map(FacilityController::trainerView).toList();
  }

  @GetMapping("/sports")
  public List<String> sports() {
    return Arrays.stream(Sport.values()).map(Enum::name).toList();
  }

  private static Map<String, Object> trainerView(TrainerSnapshot t) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", t.id().value());
    view.put("displayName", t.displayName());
    view.put("bio", t.bio());
    view.put("sport", t.sport());
    view.put("hourlyRate", t.hourlyRate());
    view.put("active", t.active());
    return view;
  }

  private static String normalise(String value) {
    if (value.length() == 10) {
      return value + "T00:00:00Z";
    }
    return value;
  }
}
