package com.slotsnap.membership.api;

import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.UserId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Published interface: the only way other contexts may look up members. */
public interface MemberDirectory {

  MemberSnapshot require(MemberId memberId);

  Optional<MemberSnapshot> findByUserId(UserId userId);

  List<MemberSnapshot> findByIds(Collection<MemberId> memberIds);

  List<MemberSnapshot> all();

  /** Creates the member record plus their trial membership after registration. */
  MemberId onboard(UserId userId, String phone);
}
