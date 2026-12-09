package com.slotsnap.identity.infra;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Persistence for refresh tokens. */
public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, UUID> {

  Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);

  @Modifying
  @Query("delete from RefreshTokenEntity t where t.userId = :userId")
  void deleteByUserId(UUID userId);

  @Modifying
  @Query("delete from RefreshTokenEntity t where t.expiresAt < :cutoff")
  void deleteExpired(Instant cutoff);
}
