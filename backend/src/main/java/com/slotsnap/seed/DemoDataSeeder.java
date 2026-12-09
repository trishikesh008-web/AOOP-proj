package com.slotsnap.seed;

import com.slotsnap.booking.app.PricingService;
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
import com.slotsnap.identity.domain.Role;
import com.slotsnap.identity.infra.UserEntity;
import com.slotsnap.identity.infra.UserRepository;
import com.slotsnap.membership.api.TierInfo;
import com.slotsnap.membership.app.CreditService;
import com.slotsnap.membership.app.TierCatalogService;
import com.slotsnap.membership.domain.SubscriptionStatus;
import com.slotsnap.membership.infra.MemberEntity;
import com.slotsnap.membership.infra.MemberRepository;
import com.slotsnap.membership.infra.SubscriptionEntity;
import com.slotsnap.membership.infra.SubscriptionRepository;
import com.slotsnap.shared.domain.TierCode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds realistic demo data: two facilities, courts, trainers, classes (including a deliberately
 * tiny class for the waitlist demo), demo accounts and a pool of members for concurrency demos.
 *
 * <p>Idempotent: it does nothing when the demo admin already exists.
 */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
  public static final String DEMO_PASSWORD = "Member@12345";

  private final UserRepository users;
  private final MemberRepository members;
  private final SubscriptionRepository subscriptions;
  private final FacilityRepository facilities;
  private final CourtRepository courts;
  private final TrainerRepository trainers;
  private final FitnessClassRepository classes;
  private final MaintenanceBlockRepository maintenance;
  private final TrainerAvailabilityRepository availability;
  private final PasswordEncoder passwordEncoder;
  private final PricingService pricing;
  private final TierCatalogService tiers;
  private final CreditService credits;

  public DemoDataSeeder(
      UserRepository users,
      MemberRepository members,
      SubscriptionRepository subscriptions,
      FacilityRepository facilities,
      CourtRepository courts,
      TrainerRepository trainers,
      FitnessClassRepository classes,
      MaintenanceBlockRepository maintenance,
      TrainerAvailabilityRepository availability,
      PasswordEncoder passwordEncoder,
      PricingService pricing,
      TierCatalogService tiers,
      CreditService credits) {
    this.users = users;
    this.members = members;
    this.subscriptions = subscriptions;
    this.facilities = facilities;
    this.courts = courts;
    this.trainers = trainers;
    this.classes = classes;
    this.maintenance = maintenance;
    this.availability = availability;
    this.passwordEncoder = passwordEncoder;
    this.pricing = pricing;
    this.tiers = tiers;
    this.credits = credits;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (users.existsByEmailIgnoreCase("admin@slotsnap.local")) {
      log.info("Demo data already present; skipping seed");
      return;
    }
    pricing.seedDefaultsIfEmpty();

    UserEntity admin = user("admin@slotsnap.local", "Admin@12345", "Aarav Admin", Role.ADMIN);
    UserEntity trainerUser =
        user("trainer@slotsnap.local", "Trainer@12345", "Rohan Coach", Role.TRAINER);

    FacilityEntity arena =
        facility(
            "SlotSnap Arena",
            "100 Feet Road, Indiranagar",
            "Bengaluru",
            LocalTime.of(6, 0),
            LocalTime.of(23, 0));
    FacilityEntity fitpoint =
        facility(
            "FitPoint Koramangala",
            "80 Feet Road, Koramangala",
            "Bengaluru",
            LocalTime.of(5, 30),
            LocalTime.of(22, 30));

    CourtEntity court1 = court(arena, "Centre Court", Sport.TENNIS, "1200.00");
    CourtEntity court2 = court(arena, "Court 2", Sport.TENNIS, "900.00");
    CourtEntity court3 = court(arena, "Badminton 1", Sport.BADMINTON, "600.00");
    CourtEntity court4 = court(fitpoint, "Turf A", Sport.FOOTBALL, "1500.00");
    CourtEntity court5 = court(fitpoint, "Gym Floor", Sport.GYM, "400.00");
    court(fitpoint, "Basketball Court", Sport.BASKETBALL, "800.00");

    TrainerEntity trainer =
        trainer(
            trainerUser,
            "Rohan Mehta",
            "Former state tennis player. Strength and conditioning.",
            Sport.TENNIS,
            "800.00");
    TrainerEntity yogaTrainer =
        trainer(null, "Ananya Iyer", "Certified yoga and mobility coach.", Sport.YOGA, "700.00");
    trainer(null, "Kabir Shah", "Badminton skills and footwork.", Sport.BADMINTON, "650.00");

    maintenance.save(
        block(
            court2,
            at(LocalDate.now(ZONE).plusDays(1), LocalTime.of(10, 0)),
            at(LocalDate.now(ZONE).plusDays(1), LocalTime.of(12, 0)),
            "Resurfacing"));

    for (int day = 0; day < 7; day++) {
      LocalDate date = LocalDate.now(ZONE).plusDays(day);
      availability.save(
          availability(trainer, at(date, LocalTime.of(9, 0)), at(date, LocalTime.of(12, 0))));
    }

    Instant now = Instant.now();
    for (int day = 1; day <= 10; day++) {
      LocalDate date = LocalDate.now(ZONE).plusDays(day);
      classes.save(
          fitnessClass(
              arena,
              court1,
              trainer,
              "Morning Tennis Drill",
              Sport.TENNIS,
              at(date, LocalTime.of(7, 0)),
              60,
              10,
              "750.00"));
      classes.save(
          fitnessClass(
              fitpoint,
              court5,
              yogaTrainer,
              "Power Yoga",
              Sport.YOGA,
              at(date, LocalTime.of(18, 30)),
              45,
              12,
              "450.00"));
      classes.save(
          fitnessClass(
              arena,
              court3,
              trainer(null, "Kabir Shah", "Badminton", Sport.BADMINTON, "650.00"),
              "Badminton Clinic",
              Sport.BADMINTON,
              at(date, LocalTime.of(19, 0)),
              60,
              8,
              "550.00"));
    }
    // Deliberately small class for the waitlist promotion demo.
    classes.save(
        fitnessClass(
            arena,
            court3,
            trainer,
            "Sunrise HIIT (1 seat)",
            Sport.GYM,
            at(LocalDate.now(ZONE).plusDays(1), LocalTime.of(6, 30)),
            60,
            1,
            "500.00"));
    // A class that starts soon, for last-minute demos.
    classes.save(
        fitnessClass(
            fitpoint,
            court5,
            yogaTrainer,
            "Lunch Flow",
            Sport.YOGA,
            at(
                LocalDate.now(ZONE),
                LocalTime.now(ZONE).plusHours(2).truncatedTo(ChronoUnit.HOURS).plusHours(1)),
            45,
            10,
            "400.00"));

    MemberEntity priya =
        member(
            user("priya@slotsnap.local", DEMO_PASSWORD, "Priya Sharma", Role.MEMBER),
            "9876543210",
            TierCode.ELITE);
    MemberEntity arjun =
        member(
            user("arjun@slotsnap.local", DEMO_PASSWORD, "Arjun Rao", Role.MEMBER),
            "9876543211",
            TierCode.PREMIUM);
    member(
        user("meera@slotsnap.local", DEMO_PASSWORD, "Meera Nair", Role.MEMBER),
        "9876543212",
        TierCode.BASIC);

    for (int i = 1; i <= 30; i++) {
      UserEntity u =
          user("load" + i + "@slotsnap.local", "Load@12345", "Load Member " + i, Role.MEMBER);
      member(
          u, "90000000" + String.format("%02d", i), i % 3 == 0 ? TierCode.BASIC : TierCode.ELITE);
    }

    // Give the Elite demo member two class credits to show credit redemption.
    credits.grantMonthly(
        com.slotsnap.shared.domain.MemberId.of(priya.getId()),
        2,
        CreditService.period(Instant.now()));
    log.info(
        "Seeded demo data: facilities={}, courts={}, classes={}, members={}",
        facilities.count(),
        courts.count(),
        classes.count(),
        members.count());
    log.info(
        "Demo logins: admin@slotsnap.local / Admin@12345, trainer@slotsnap.local / Trainer@12345, priya@slotsnap.local / {}",
        DEMO_PASSWORD);
    log.info("Members with subscriptions: {} (admin {})", subscriptions.count(), admin.getEmail());
  }

  private UserEntity user(String email, String password, String name, Role role) {
    UserEntity user = new UserEntity();
    user.setEmail(email);
    user.setPasswordHash(passwordEncoder.encode(password));
    user.setFullName(name);
    user.setRole(role);
    user.setEmailVerified(true);
    user.setTimezone("Asia/Kolkata");
    return users.save(user);
  }

  private MemberEntity member(UserEntity user, String phone, TierCode tier) {
    MemberEntity member = new MemberEntity();
    member.setUserId(user.getId());
    member.setPhone(phone);
    member = members.saveAndFlush(member);
    TierInfo info = tiers.all().stream().filter(t -> t.code() == tier).findFirst().orElseThrow();
    SubscriptionEntity subscription = new SubscriptionEntity();
    subscription.setMemberId(member.getId());
    subscription.setTier(tier);
    subscription.setStatus(SubscriptionStatus.ACTIVE);
    subscription.setStartedAt(Instant.now().minus(5, ChronoUnit.DAYS));
    subscription.setExpiresAt(Instant.now().plus(25, ChronoUnit.DAYS));
    subscription.setPricePaid(info.monthlyPrice().amount());
    subscriptions.save(subscription);
    credits.grantMonthly(
        com.slotsnap.shared.domain.MemberId.of(member.getId()),
        info.monthlyCredits(),
        CreditService.period(Instant.now()));
    return member;
  }

  private FacilityEntity facility(
      String name, String address, String city, LocalTime opens, LocalTime closes) {
    FacilityEntity facility = new FacilityEntity();
    facility.setName(name);
    facility.setAddress(address);
    facility.setCity(city);
    facility.setOpensAt(opens);
    facility.setClosesAt(closes);
    return facilities.save(facility);
  }

  private CourtEntity court(FacilityEntity facility, String name, Sport sport, String price) {
    CourtEntity court = new CourtEntity();
    court.setFacilityId(facility.getId());
    court.setName(name);
    court.setSport(sport);
    court.setBasePrice(new BigDecimal(price));
    return courts.save(court);
  }

  private TrainerEntity trainer(
      UserEntity user, String name, String bio, Sport sport, String hourlyRate) {
    TrainerEntity trainer = new TrainerEntity();
    trainer.setUserId(user == null ? null : user.getId());
    trainer.setDisplayName(name);
    trainer.setBio(bio);
    trainer.setSport(sport);
    trainer.setHourlyRate(new BigDecimal(hourlyRate));
    return trainers.save(trainer);
  }

  private MaintenanceBlockEntity block(CourtEntity court, Instant from, Instant to, String reason) {
    MaintenanceBlockEntity block = new MaintenanceBlockEntity();
    block.setCourtId(court.getId());
    block.setStartsAt(from);
    block.setEndsAt(to);
    block.setReason(reason);
    return block;
  }

  private TrainerAvailabilityEntity availability(TrainerEntity trainer, Instant from, Instant to) {
    TrainerAvailabilityEntity window = new TrainerAvailabilityEntity();
    window.setTrainerId(trainer.getId());
    window.setStartsAt(from);
    window.setEndsAt(to);
    return window;
  }

  private FitnessClassEntity fitnessClass(
      FacilityEntity facility,
      CourtEntity court,
      TrainerEntity trainer,
      String title,
      Sport sport,
      Instant start,
      int minutes,
      int capacity,
      String price) {
    FitnessClassEntity entity = new FitnessClassEntity();
    entity.setFacilityId(facility.getId());
    entity.setCourtId(court.getId());
    entity.setTrainerId(trainer.getId());
    entity.setTitle(title);
    entity.setDescription("Seeded demo class: " + title);
    entity.setSport(sport);
    entity.setStartsAt(start);
    entity.setEndsAt(start.plus(minutes, ChronoUnit.MINUTES));
    entity.setCapacity(capacity);
    entity.setBasePrice(new BigDecimal(price));
    entity.setStatus(ClassStatus.SCHEDULED);
    return entity;
  }

  private static Instant at(LocalDate date, LocalTime time) {
    return date.atTime(time).atZone(ZONE).toInstant();
  }
}
