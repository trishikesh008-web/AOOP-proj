package com.slotsnap.booking.infra;

import com.slotsnap.booking.domain.pricing.PricingKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Admin-editable peak/off-peak/weekend pricing rule. */
@Entity
@Table(name = "pricing_rule")
@Getter
@Setter
@NoArgsConstructor
public class PricingRuleEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(nullable = false)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private PricingKind kind;

  @Column(name = "days_of_week", nullable = false, columnDefinition = "smallint[]")
  private Integer[] daysOfWeek;

  @Column(name = "start_time")
  private LocalTime startTime;

  @Column(name = "end_time")
  private LocalTime endTime;

  @Column(nullable = false)
  private BigDecimal multiplier;

  @Column(nullable = false)
  private int priority;

  @Column(nullable = false)
  private boolean active = true;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt = Instant.now();
}
