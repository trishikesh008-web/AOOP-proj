package com.slotsnap.admin.web;

import com.slotsnap.admin.app.AdminAnalyticsService;
import com.slotsnap.audit.AuditService;
import com.slotsnap.membership.api.TierInfo;
import com.slotsnap.membership.app.TierCatalogService;
import com.slotsnap.shared.domain.TierCode;
import com.slotsnap.shared.outbox.OutboxAdminService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin dashboards, reports, tier editing, audit log and outbox monitor. */
@RestController
@RequestMapping("/api/admin")
public class AdminDashboardController {

  private final AdminAnalyticsService analytics;
  private final TierCatalogService tiers;
  private final AuditService audit;
  private final OutboxAdminService outbox;

  public AdminDashboardController(
      AdminAnalyticsService analytics,
      TierCatalogService tiers,
      AuditService audit,
      OutboxAdminService outbox) {
    this.analytics = analytics;
    this.tiers = tiers;
    this.audit = audit;
    this.outbox = outbox;
  }

  @GetMapping("/dashboard")
  public Map<String, Object> dashboard() {
    return Map.of(
        "kpis", analytics.kpis(),
        "revenue", analytics.revenuePerDay(14),
        "utilisation", analytics.utilisation(7),
        "peakHours", analytics.peakHeatmap(30),
        "waitlist", analytics.waitlistStats(),
        "cancellations", analytics.cancellationStats());
  }

  @GetMapping("/dashboard/revenue")
  public List<Map<String, Object>> revenue(@RequestParam(defaultValue = "14") int days) {
    return analytics.revenuePerDay(days);
  }

  @GetMapping("/dashboard/utilisation")
  public List<Map<String, Object>> utilisation(@RequestParam(defaultValue = "30") int days) {
    return analytics.utilisation(days);
  }

  @GetMapping("/dashboard/peak-hours")
  public List<Map<String, Object>> peakHours(@RequestParam(defaultValue = "30") int days) {
    return analytics.peakHeatmap(days);
  }

  @GetMapping("/dashboard/waitlist")
  public Map<String, Object> waitlist() {
    return analytics.waitlistStats();
  }

  @GetMapping("/dashboard/cancellations")
  public Map<String, Object> cancellations() {
    return analytics.cancellationStats();
  }

  @GetMapping("/export/bookings.csv")
  public ResponseEntity<String> exportBookings() {
    String csv = analytics.bookingsCsv();
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bookings.csv\"")
        .contentType(new MediaType("text", "csv"))
        .body(csv);
  }

  @GetMapping("/tiers")
  public List<TierInfo> tiers() {
    return tiers.all();
  }

  @PutMapping("/tiers/{code}")
  public TierInfo updateTier(@PathVariable TierCode code, @Valid @RequestBody TierRequest request) {
    return tiers.update(
        code,
        request.bookingWindowDays(),
        request.discountPercent(),
        request.monthlyCredits(),
        request.maxActiveBookings(),
        request.allowsPersonalTraining(),
        request.monthlyPrice());
  }

  @GetMapping("/audit")
  public List<Map<String, Object>> audit(@RequestParam(defaultValue = "100") int limit) {
    return audit.recent(limit);
  }

  @GetMapping("/outbox")
  public Map<String, Object> outbox() {
    return Map.of(
        "summary", outbox.summary(),
        "pending", outbox.pending(50),
        "deadLetters", outbox.deadLetters(false));
  }

  @PostMapping("/outbox/dead-letters/{id}/retry")
  public void retry(@PathVariable java.util.UUID id) {
    outbox.retry(id);
  }

  /** Tier editing payload. */
  public record TierRequest(
      @Min(1) int bookingWindowDays,
      @Min(0) int discountPercent,
      @Min(0) int monthlyCredits,
      @Min(1) int maxActiveBookings,
      boolean allowsPersonalTraining,
      @NotNull @DecimalMin("0.0") BigDecimal monthlyPrice) {}
}
