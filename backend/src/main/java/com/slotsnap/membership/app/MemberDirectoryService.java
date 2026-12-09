package com.slotsnap.membership.app;

import com.slotsnap.identity.api.UserDirectory;
import com.slotsnap.membership.api.MemberDirectory;
import com.slotsnap.membership.api.MemberSnapshot;
import com.slotsnap.membership.infra.MemberEntity;
import com.slotsnap.membership.infra.MemberRepository;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.UserId;
import com.slotsnap.shared.web.NotFoundException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Adapter implementing the published member lookup interface. */
@Service
public class MemberDirectoryService implements MemberDirectory {

  private final MemberRepository members;
  private final UserDirectory users;

  public MemberDirectoryService(MemberRepository members, UserDirectory users) {
    this.members = members;
    this.users = users;
  }

  @Override
  public MemberSnapshot require(MemberId memberId) {
    return findById(memberId)
        .orElseThrow(
            () -> new NotFoundException("MEMBER_NOT_FOUND", "Member " + memberId + " not found"));
  }

  @Override
  public Optional<MemberSnapshot> findByUserId(UserId userId) {
    return members.findByUserId(userId.value()).flatMap(this::toSnapshot);
  }

  @Override
  public List<MemberSnapshot> findByIds(Collection<MemberId> memberIds) {
    if (memberIds.isEmpty()) {
      return List.of();
    }
    return members.findAllById(memberIds.stream().map(MemberId::value).toList()).stream()
        .map(this::toSnapshot)
        .flatMap(Optional::stream)
        .toList();
  }

  @Override
  public List<MemberSnapshot> all() {
    return members.findAll().stream().map(this::toSnapshot).flatMap(Optional::stream).toList();
  }

  @Override
  @Transactional
  public MemberId onboard(UserId userId, String phone) {
    return members
        .findByUserId(userId.value())
        .map(existing -> MemberId.of(existing.getId()))
        .orElseGet(
            () -> {
              MemberEntity member = new MemberEntity();
              member.setUserId(userId.value());
              member.setPhone(phone);
              return MemberId.of(members.save(member).getId());
            });
  }

  private Optional<MemberSnapshot> findById(MemberId memberId) {
    return members.findById(memberId.value()).flatMap(this::toSnapshot);
  }

  private Optional<MemberSnapshot> toSnapshot(MemberEntity member) {
    return users
        .find(UserId.of(member.getUserId()))
        .map(
            user ->
                new MemberSnapshot(
                    MemberId.of(member.getId()),
                    UserId.of(member.getUserId()),
                    user.fullName(),
                    user.email(),
                    member.getPhone(),
                    member.isEmailOptIn(),
                    member.isPushOptIn(),
                    user.timezone(),
                    user.pushToken()));
  }
}
