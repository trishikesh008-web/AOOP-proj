package com.slotsnap.identity.infra;

import com.slotsnap.identity.domain.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Login account (identity infrastructure, not a domain entity). */
@Entity
@Table(name = "app_user")
@Getter
@Setter
@NoArgsConstructor
public class UserEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(nullable = false, unique = true)
  private String email;

  @Column(name = "password_hash", nullable = false)
  private String passwordHash;

  @Column(name = "full_name", nullable = false)
  private String fullName;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Role role;

  @Column(name = "email_verified", nullable = false)
  private boolean emailVerified;

  @Column(name = "verification_token")
  private String verificationToken;

  @Column(name = "verification_expires_at")
  private Instant verificationExpiresAt;

  @Column(name = "failed_login_attempts", nullable = false)
  private int failedLoginAttempts;

  @Column(name = "locked_until")
  private Instant lockedUntil;

  @Column(nullable = false)
  private String timezone = "Asia/Kolkata";

  @Column(name = "expo_push_token")
  private String expoPushToken;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();
}
