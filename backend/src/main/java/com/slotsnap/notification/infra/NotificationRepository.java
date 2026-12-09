package com.slotsnap.notification.infra;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for notifications. */
public interface NotificationRepository extends JpaRepository<NotificationEntity, UUID> {

  List<NotificationEntity> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

  long countByUserIdAndReadAtIsNull(UUID userId);

  boolean existsByDedupeKey(String dedupeKey);
}
