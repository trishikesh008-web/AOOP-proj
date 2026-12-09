package com.slotsnap.membership.infra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Persistence for members. */
@Entity
@Table(name = "member")
@Getter
@Setter
@NoArgsConstructor
public class MemberEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "user_id", nullable = false, unique = true)
  private UUID userId;

  private String phone;

  @Column(name = "email_opt_in", nullable = false)
  private boolean emailOptIn = true;

  @Column(name = "push_opt_in", nullable = false)
  private boolean pushOptIn = true;

  @Column(name = "joined_at", nullable = false)
  private Instant joinedAt = Instant.now();
}
