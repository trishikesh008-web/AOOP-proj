package com.slotsnap.admin.app;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Read-model queries for the admin dashboard. Reporting reads the database directly (no domain
 * entities are shared between contexts) and every query is covered by an index documented in
 * docs/PERFORMANCE.md.
 */
@Service
public class AdminAnalyticsService {

  private final JdbcTemplate jdbc;

  public AdminAnalyticsService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** Headline KPIs for the dashboard. */
  public Map<String, Object> kpis() {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put(
        "bookingsToday",
        jdbc.queryForObject(
            "select count(*) from booking where slot_start >= current_date "
                + "and slot_start < current_date + interval '1 day'",
            Integer.class));
    result.put(
        "revenueToday",
        jdbc.queryForObject(
            "select coalesce(sum(amount), 0) from payment where status = 'CAPTURED' "
                + "and captured_at >= current_date",
            BigDecimal.class));
    result.put(
        "activeMembers",
        jdbc.queryForObject(
            "select count(*) from subscription where status = 'ACTIVE'", Integer.class));
    result.put(
        "waitlistedNow",
        jdbc.queryForObject(
            "select count(*) from waitlist_entry where status = 'WAITING'", Integer.class));
    result.put("cancellationRate", cancellationRate());
    result.put("utilisation", utilisationPercent(7));
    result.put(
        "outboxPending",
        jdbc.queryForObject(
            "select count(*) from outbox_event where published_at is null", Integer.class));
    return result;
  }

  /** Revenue captured per day. */
  public List<Map<String, Object>> revenuePerDay(int days) {
    return jdbc.query(
        "select captured_at::date as day, coalesce(sum(amount),0) as revenue, count(*) as payments "
            + "from payment where status = 'CAPTURED' and captured_at > now() - (? || ' days')::interval "
            + "group by 1 order by 1",
        (rs, i) -> {
          Map<String, Object> row = new LinkedHashMap<>();
          row.put("day", rs.getDate("day").toLocalDate().toString());
          row.put("revenue", rs.getBigDecimal("revenue"));
          row.put("payments", rs.getInt("payments"));
          return row;
        },
        Math.max(1, Math.min(days, 90)));
  }

  /** Court utilisation: booked minutes against a 12-hour operating day. */
  public List<Map<String, Object>> utilisation(int days) {
    return jdbc.query(
        "select f.name as facility, c.name as court, "
            + "coalesce(sum(extract(epoch from (b.slot_end - b.slot_start)) / 60), 0) as booked_minutes "
            + "from court c join facility f on f.id = c.facility_id "
            + "left join booking b on b.court_id = c.id "
            + "and b.status in ('CONFIRMED','COMPLETED') "
            + "and b.slot_start > now() - (? || ' days')::interval "
            + "where c.active group by f.name, c.name order by booked_minutes desc",
        (rs, i) -> {
          long minutes = rs.getLong("booked_minutes");
          double capacity = 12.0 * 60.0 * Math.max(1, Math.min(days, 90));
          Map<String, Object> row = new LinkedHashMap<>();
          row.put("facility", rs.getString("facility"));
          row.put("court", rs.getString("court"));
          row.put("bookedMinutes", minutes);
          row.put("utilisationPercent", Math.round(minutes / capacity * 1000.0) / 10.0);
          return row;
        },
        Math.max(1, Math.min(days, 90)));
  }

  /** Booking counts by weekday and hour (facility local time). */
  public List<Map<String, Object>> peakHeatmap(int days) {
    return jdbc.query(
        "select extract(isodow from (slot_start at time zone 'Asia/Kolkata')) as dow, "
            + "extract(hour from (slot_start at time zone 'Asia/Kolkata')) as hour, count(*) as bookings "
            + "from booking where status in ('CONFIRMED','COMPLETED') "
            + "and slot_start > now() - (? || ' days')::interval group by 1, 2 order by 1, 2",
        (rs, i) -> {
          Map<String, Object> row = new LinkedHashMap<>();
          row.put("dayOfWeek", rs.getInt("dow"));
          row.put("hour", rs.getInt("hour"));
          row.put("bookings", rs.getInt("bookings"));
          return row;
        },
        Math.max(1, Math.min(days, 90)));
  }

  /** Waitlist fill rate. */
  public Map<String, Object> waitlistStats() {
    Map<String, Object> row =
        jdbc.queryForObject(
            "select count(*) as total, count(*) filter (where status = 'PROMOTED') as promoted, "
                + "count(*) filter (where status = 'SKIPPED') as skipped "
                + "from waitlist_entry",
            (rs, i) -> {
              Map<String, Object> map = new LinkedHashMap<>();
              int total = rs.getInt("total");
              int promoted = rs.getInt("promoted");
              map.put("total", total);
              map.put("promoted", promoted);
              map.put("skipped", rs.getInt("skipped"));
              map.put(
                  "fillRatePercent",
                  total == 0 ? 0.0 : Math.round(promoted * 1000.0 / total) / 10.0);
              return map;
            });
    return row;
  }

  /** Cancellation rate over the last 30 days. */
  public Map<String, Object> cancellationStats() {
    return jdbc.queryForObject(
        "select count(*) filter (where status = 'CANCELLED') as cancelled, count(*) as total "
            + "from booking where created_at > now() - interval '30 days'",
        (rs, i) -> {
          Map<String, Object> map = new LinkedHashMap<>();
          int cancelled = rs.getInt("cancelled");
          int total = rs.getInt("total");
          map.put("cancelled", cancelled);
          map.put("total", total);
          map.put("ratePercent", total == 0 ? 0.0 : Math.round(cancelled * 1000.0 / total) / 10.0);
          return map;
        });
  }

  /** Bookings CSV export (RFC 4180 quoting). */
  public String bookingsCsv() {
    StringBuilder csv =
        new StringBuilder("reference,member,email,kind,title,start_utc,status,amount\n");
    jdbc.query(
        "select b.reference, coalesce(u.full_name, 'Member') member, coalesce(u.email, '') email, "
            + "b.kind, coalesce(c.title, 'Court ' || ct.name, b.reference) title, b.slot_start, "
            + "b.status, b.amount "
            + "from booking b join member m on m.id = b.member_id join app_user u on u.id = m.user_id "
            + "left join fitness_class c on c.id = b.class_id left join court ct on ct.id = b.court_id "
            + "order by b.created_at desc limit 5000",
        rs -> {
          csv.append(quote(rs.getString("reference")))
              .append(',')
              .append(quote(rs.getString("member")))
              .append(',')
              .append(quote(rs.getString("email")))
              .append(',')
              .append(quote(rs.getString("kind")))
              .append(',')
              .append(quote(rs.getString("title")))
              .append(',')
              .append(quote(rs.getTimestamp("slot_start").toInstant().toString()))
              .append(',')
              .append(quote(rs.getString("status")))
              .append(',')
              .append(rs.getBigDecimal("amount"))
              .append('\n');
        });
    return csv.toString();
  }

  private double cancellationRate() {
    Map<String, Object> stats = cancellationStats();
    return ((Number) stats.get("ratePercent")).doubleValue();
  }

  private double utilisationPercent(int days) {
    Double minutes =
        jdbc.queryForObject(
            "select coalesce(sum(extract(epoch from (slot_end - slot_start)) / 60), 0) "
                + "from booking where status in ('CONFIRMED','COMPLETED') "
                + "and slot_start > now() - (? || ' days')::interval",
            Double.class,
            days);
    Integer courts = jdbc.queryForObject("select count(*) from court where active", Integer.class);
    double capacity = Math.max(1, courts == null ? 1 : courts) * 12.0 * 60.0 * days;
    return Math.round((minutes == null ? 0 : minutes) / capacity * 1000.0) / 10.0;
  }

  private static String quote(String value) {
    if (value == null) {
      return "";
    }
    return '"' + value.replace("\"", "\"\"") + '"';
  }

  /** Local-date helper used by dashboards/tests. */
  public static LocalDate today() {
    return LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
  }
}
