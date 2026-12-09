package com.slotsnap.membership.web;

import com.slotsnap.identity.api.UserDirectory;
import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.membership.api.MemberDirectory;
import com.slotsnap.membership.api.MemberSnapshot;
import com.slotsnap.membership.api.MembershipEntitlements;
import com.slotsnap.membership.app.MembershipService;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.UserId;
import com.slotsnap.shared.web.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Profile and notification-preference endpoints for the signed-in member. */
@RestController
@RequestMapping("/api/me")
public class MemberController {

  private final MemberDirectory directory;
  private final MembershipEntitlements entitlements;
  private final MembershipService memberships;
  private final UserDirectory users;

  public MemberController(
      MemberDirectory directory,
      MembershipEntitlements entitlements,
      MembershipService memberships,
      UserDirectory users) {
    this.directory = directory;
    this.entitlements = entitlements;
    this.memberships = memberships;
    this.users = users;
  }

  @GetMapping
  public Map<String, Object> profile(@AuthenticationPrincipal CurrentUser user) {
    MemberSnapshot member = requireMember(user);
    var account = users.require(UserId.of(user.userId()));
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("id", member.id());
    result.put("userId", member.userId());
    result.put("fullName", member.fullName());
    result.put("email", member.email());
    result.put("phone", member.phone());
    result.put("timezone", account.timezone());
    result.put("emailOptIn", member.emailOptIn());
    result.put("pushOptIn", member.pushOptIn());
    result.put("emailVerified", account.emailVerified());
    result.put("membership", entitlements.entitlements(member.id()));
    return result;
  }

  @PutMapping("/profile")
  public Map<String, Object> updateProfile(
      @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody ProfileRequest request) {
    memberships.updatePhone(requireMember(user).id(), request.phone());
    return profile(user);
  }

  @PutMapping("/preferences")
  public Map<String, Object> updatePreferences(
      @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody PreferenceRequest request) {
    MemberId memberId = requireMember(user).id();
    memberships.updatePreferences(memberId, request.emailOptIn(), request.pushOptIn());
    MemberSnapshot member = directory.require(memberId);
    return Map.of("emailOptIn", member.emailOptIn(), "pushOptIn", member.pushOptIn());
  }

  private MemberSnapshot requireMember(CurrentUser user) {
    if (user.memberId() == null) {
      throw new NotFoundException("MEMBER_NOT_FOUND", "This account has no member profile");
    }
    return directory.require(MemberId.of(user.memberId()));
  }

  /** Profile update payload. */
  public record ProfileRequest(@Size(max = 30) String phone) {}

  /** Channel preferences. */
  public record PreferenceRequest(@NotNull Boolean emailOptIn, @NotNull Boolean pushOptIn) {}
}
