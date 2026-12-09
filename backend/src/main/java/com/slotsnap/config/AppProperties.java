package com.slotsnap.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Typed application configuration. Every value is documented in application.yml and can be
 * overridden by environment variables; no secrets are hard-coded.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Security security,
    Booking booking,
    Pricing pricing,
    Outbox outbox,
    Notifications notifications,
    Seed seed,
    Demo demo,
    Razorpay razorpay) {

  /** Authentication and transport hardening. */
  public record Security(
      String jwtSecret,
      long accessTtlSeconds,
      long refreshTtlSeconds,
      String issuer,
      int maxFailedLogins,
      int lockoutMinutes,
      List<String> corsAllowedOrigins,
      int rateLimitPerMinute,
      boolean exposeVerificationToken) {

    public Security {
      if (jwtSecret == null || jwtSecret.length() < 32) {
        throw new IllegalArgumentException(
            "app.security.jwt-secret must be at least 32 characters");
      }
      corsAllowedOrigins =
          corsAllowedOrigins == null
              ? List.of("http://localhost:5173")
              : List.copyOf(corsAllowedOrigins);
    }
  }

  /** Booking lifecycle timing and refund thresholds. */
  public record Booking(
      int paymentHoldMinutes,
      int promotionHoldMinutes,
      int cancellationFreeHours,
      int cancellationHalfRefundHours,
      int maxActiveBookingsHardCap) {}

  /** Default pricing multipliers seeded into the pricing_rule table. */
  public record Pricing(
      String defaultPeakMultiplier,
      String defaultOffpeakMultiplier,
      String defaultWeekendMultiplier) {}

  /** Transactional outbox relay tuning. */
  public record Outbox(int pollIntervalMs, int batchSize, int maxAttempts, long baseBackoffMs) {}

  /** Notification delivery settings. */
  public record Notifications(String from, boolean emailEnabled) {}

  /** Demo seeding switch. */
  public record Seed(boolean enabled) {}

  /** Demo behaviour switches (gateway selection). */
  public record Demo(String gateway) {}

  /** Razorpay test-mode credentials (empty means the Fake gateway is used). */
  public record Razorpay(String keyId, String keySecret, String webhookSecret, String baseUrl) {}
}
