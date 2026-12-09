package com.slotsnap.membership.infra;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for members. */
public interface MemberRepository extends JpaRepository<MemberEntity, UUID> {

  Optional<MemberEntity> findByUserId(UUID userId);
}
