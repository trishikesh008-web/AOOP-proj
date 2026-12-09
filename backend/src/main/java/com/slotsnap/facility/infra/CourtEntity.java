package com.slotsnap.facility.infra;

import com.slotsnap.facility.domain.Sport;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A bookable court inside a facility. */
@Entity
@Table(name = "court")
@Getter
@Setter
@NoArgsConstructor
public class CourtEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "facility_id", nullable = false)
  private UUID facilityId;

  @Column(nullable = false)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Sport sport;

  @Column(name = "base_price", nullable = false)
  private BigDecimal basePrice;

  @Column(nullable = false)
  private boolean active = true;

  @Version
  @Column(nullable = false)
  private long version;
}
