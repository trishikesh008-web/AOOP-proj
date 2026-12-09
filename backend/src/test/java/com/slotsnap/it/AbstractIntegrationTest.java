package com.slotsnap.it;

import com.slotsnap.config.AppProperties;
import com.slotsnap.identity.app.JwtService;
import com.slotsnap.identity.domain.Role;
import com.slotsnap.shared.outbox.OutboxDeliveryService;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for the integration tests.
 *
 * <p>A real PostgreSQL 16 is required because the guarantees under test live in the database:
 * exclusion constraints, {@code FOR UPDATE SKIP LOCKED} leases and unique indexes. Testcontainers
 * provides the database when Docker is available (this is what CI uses). Without Docker the tests
 * fall back to a local cluster, on port 5540 by default; start it with {@code scripts/pg-start.ps1}
 * or point {@code TEST_DB_URL} at any PostgreSQL 16 instance. The test database is created if it
 * does not exist and Flyway migrates it on first use.
 *
 * <p>Tests are in package {@code com.slotsnap.it} so the ArchUnit context rules, which only scan
 * the bounded-context packages, do not treat test fixtures as production code.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

  protected static final String WEBHOOK_SECRET = "test-webhook-secret";

  /** Any syntactically valid BCrypt hash; tests authenticate with a real JWT, never a password. */
  private static final String PASSWORD_HASH =
      "$2a$12$C6UzMDM.H6dfI/f/IKcEeO5YQ0fy0kZ0h7f8x7pgk7bZbX1Fk2m9e";

  private static final String DEFAULT_DATABASE_URL =
      "jdbc:postgresql://127.0.0.1:5540/slotsnap_test";

  private static final String DATABASE_URL =
      System.getenv().getOrDefault("TEST_DB_URL", DEFAULT_DATABASE_URL);
  private static final String DATABASE_USER =
      System.getenv().getOrDefault("TEST_DB_USER", "slotsnap");
  private static final String DATABASE_PASSWORD =
      System.getenv().getOrDefault("TEST_DB_PASSWORD", "slotsnap");

  private static final boolean USE_CONTAINER = dockerAvailable();
  private static final PostgreSQLContainer<?> POSTGRES =
      USE_CONTAINER
          ? new PostgreSQLContainer<>("postgres:16.9-alpine").withDatabaseName("slotsnap_test")
          : null;

  static {
    if (USE_CONTAINER) {
      POSTGRES.start();
    } else {
      ensureLocalDatabase();
    }
  }

  @LocalServerPort protected int port;

  @Autowired protected JdbcTemplate jdbc;
  @Autowired protected JwtService jwtService;
  @Autowired protected AppProperties properties;
  @Autowired protected OutboxDeliveryService deliveryService;

  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

  /** Empties every business table but keeps the migration-seeded tier catalogue. */
  @BeforeEach
  void resetDatabase() {
    jdbc.execute(
        "truncate table booking, class_enrollment, waitlist_entry, pricing_rule, facility, court,"
            + " maintenance_block, trainer, trainer_availability, trainer_session, fitness_class,"
            + " member, subscription, credit_ledger, payment, refund, saved_payment_method,"
            + " webhook_event, notification, audit_log, outbox_event, outbox_dead_letter,"
            + " processed_event, app_user, refresh_token restart identity cascade");
  }

  @DynamicPropertySource
  static void datasource(DynamicPropertyRegistry registry) {
    if (USE_CONTAINER) {
      registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
      registry.add("spring.datasource.username", POSTGRES::getUsername);
      registry.add("spring.datasource.password", POSTGRES::getPassword);
      return;
    }
    registry.add("spring.datasource.url", () -> DATABASE_URL);
    registry.add("spring.datasource.username", () -> DATABASE_USER);
    registry.add("spring.datasource.password", () -> DATABASE_PASSWORD);
  }

  protected String baseUrl() {
    return "http://127.0.0.1:" + port;
  }

  /** Runs a JSON request against the running application. */
  protected HttpResponse<String> send(HttpRequest request) {
    try {
      return client.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (Exception e) {
      throw new IllegalStateException("HTTP call failed: " + request.uri(), e);
    }
  }

  protected HttpRequest jsonPost(String path, String body, Map<String, String> headers) {
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(URI.create(baseUrl() + path))
            .header("Content-Type", "application/json")
            .timeout(Duration.ofSeconds(90))
            .POST(HttpRequest.BodyPublishers.ofString(body));
    headers.forEach(builder::header);
    return builder.build();
  }

  protected HttpRequest authorizedPost(String path, String token) {
    return HttpRequest.newBuilder(URI.create(baseUrl() + path))
        .header("Authorization", "Bearer " + token)
        .timeout(Duration.ofSeconds(90))
        .POST(HttpRequest.BodyPublishers.noBody())
        .build();
  }

  /**
   * Creates a user, member profile and active Basic subscription, and signs a real access token.
   */
  protected MemberFixture createMember(String label) {
    UUID userId = UUID.randomUUID();
    String email =
        label.toLowerCase() + "-" + userId.toString().substring(0, 8) + "@it.slotsnap.local";
    jdbc.update(
        "insert into app_user (id, email, password_hash, full_name, role, email_verified)"
            + " values (?, ?, ?, ?, 'MEMBER', true)",
        userId,
        email,
        PASSWORD_HASH,
        "Integration " + label);
    UUID memberId = UUID.randomUUID();
    jdbc.update("insert into member (id, user_id) values (?, ?)", memberId, userId);
    jdbc.update(
        "insert into subscription (member_id, tier, status, started_at, expires_at, price_paid)"
            + " values (?, 'BASIC', 'ACTIVE', now(), now() + interval '30 days', 0)",
        memberId);
    String token = jwtService.issueAccessToken(userId, email, Role.MEMBER, memberId);
    return new MemberFixture(userId, memberId, email, token);
  }

  /** Creates a facility with one court and one trainer. */
  protected Venue createVenue(String name) {
    UUID facilityId = UUID.randomUUID();
    jdbc.update(
        "insert into facility (id, name, address, city, timezone, opens_at, closes_at)"
            + " values (?, ?, '1 Integration Road', 'Bengaluru', 'Asia/Kolkata', time '05:00',"
            + " time '23:30')",
        facilityId,
        name);
    UUID courtId = UUID.randomUUID();
    jdbc.update(
        "insert into court (id, facility_id, name, sport, base_price)"
            + " values (?, ?, 'Court 1', 'TENNIS', 500.00)",
        courtId,
        facilityId);
    UUID trainerId = UUID.randomUUID();
    jdbc.update(
        "insert into trainer (id, display_name, bio, sport, hourly_rate)"
            + " values (?, 'Coach Integration', 'Integration tests', 'TENNIS', 800.00)",
        trainerId);
    return new Venue(facilityId, courtId, trainerId);
  }

  protected UUID createClass(
      Venue venue, int capacity, String basePrice, Instant start, Instant end) {
    UUID classId = UUID.randomUUID();
    jdbc.update(
        "insert into fitness_class (id, facility_id, court_id, trainer_id, title, description, sport,"
            + " starts_at, ends_at, capacity, base_price)"
            + " values (?, ?, ?, ?, ?, 'Created by an integration test', 'TENNIS', ?, ?, ?, ?)",
        classId,
        venue.facilityId(),
        venue.courtId(),
        venue.trainerId(),
        "IT class " + classId.toString().substring(0, 8),
        Timestamp.from(start),
        Timestamp.from(end),
        capacity,
        new BigDecimal(basePrice));
    return classId;
  }

  /** Court booking that is waiting for its payment, ready for the webhook to confirm. */
  protected UUID createPendingCourtBooking(
      MemberFixture member,
      Venue venue,
      String reference,
      Instant start,
      Instant end,
      String amount) {
    UUID bookingId = UUID.randomUUID();
    jdbc.update(
        "insert into booking (id, reference, member_id, kind, court_id, slot_start, slot_end, status,"
            + " base_amount, strategy, multiplier, tier, discount_percent, discount_amount,"
            + " credit_applied, amount, currency, price_breakdown, hold_expires_at)"
            + " values (?, ?, ?, 'COURT', ?, ?, ?, 'PENDING_PAYMENT', ?, 'BASE', 1.00, 'BASIC', 0,"
            + " 0, false, ?, 'INR', '{}'::jsonb, ?)",
        bookingId,
        reference,
        member.memberId(),
        venue.courtId(),
        Timestamp.from(start),
        Timestamp.from(end),
        new BigDecimal(amount),
        new BigDecimal(amount),
        Timestamp.from(Instant.now().plus(Duration.ofMinutes(10))));
    return bookingId;
  }

  protected int count(String sql, Object... args) {
    Integer value = jdbc.queryForObject(sql, Integer.class, args);
    return value == null ? 0 : value;
  }

  protected String statusOf(String table, UUID id) {
    return jdbc.queryForObject("select status from " + table + " where id = ?", String.class, id);
  }

  protected static Instant hoursFromNow(int hours) {
    return Instant.now().plus(Duration.ofHours(hours));
  }

  private static boolean dockerAvailable() {
    try {
      return DockerClientFactory.instance().isDockerAvailable();
    } catch (Throwable unavailable) {
      return false;
    }
  }

  private static void ensureLocalDatabase() {
    try (Connection ignored =
        DriverManager.getConnection(DATABASE_URL, DATABASE_USER, DATABASE_PASSWORD)) {
      return;
    } catch (SQLException missing) {
      // The database does not exist yet (or PostgreSQL is down); try to create it below.
    }
    String database = DATABASE_URL.substring(DATABASE_URL.lastIndexOf('/') + 1);
    String adminUrl = DATABASE_URL.substring(0, DATABASE_URL.lastIndexOf('/')) + "/postgres";
    try (Connection admin =
            DriverManager.getConnection(adminUrl, DATABASE_USER, DATABASE_PASSWORD);
        Statement statement = admin.createStatement()) {
      statement.execute("create database \"" + database + "\"");
    } catch (SQLException failure) {
      throw new IllegalStateException(
          "Cannot reach PostgreSQL at "
              + DATABASE_URL
              + ". Start Docker (Testcontainers), run scripts/pg-start.ps1, or set TEST_DB_URL.",
          failure);
    }
  }

  /** A signed-in member. */
  public record MemberFixture(UUID userId, UUID memberId, String email, String token) {}

  /** A facility with its court and trainer. */
  public record Venue(UUID facilityId, UUID courtId, UUID trainerId) {}
}
