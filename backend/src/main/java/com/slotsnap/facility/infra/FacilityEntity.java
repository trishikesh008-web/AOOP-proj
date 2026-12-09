package com.slotsnap.facility.infra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A physical facility with its opening hours. */
@Entity
@Table(name = "facility")
@Getter
@Setter
@NoArgsConstructor
public class FacilityEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(nullable = false)
  private String name;

  @Column(nullable = false)
  private String address;

  @Column(nullable = false)
  private String city;

  @Column(nullable = false)
  private String timezone = "Asia/Kolkata";

  @Column(name = "opens_at", nullable = false)
  private LocalTime opensAt = LocalTime.of(6, 0);

  @Column(name = "closes_at", nullable = false)
  private LocalTime closesAt = LocalTime.of(23, 0);

  @Column(nullable = false)
  private boolean active = true;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();
}
