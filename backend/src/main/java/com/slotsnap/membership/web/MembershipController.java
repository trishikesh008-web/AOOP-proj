package com.slotsnap.membership.web;

import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.membership.api.MemberDirectory;
import com.slotsnap.membership.api.MemberSnapshot;
import com.slotsnap.membership.api.MembershipEntitlements;
import com.slotsnap.membership.api.SubscriptionView;
import com.slotsnap.membership.api.TierInfo;
import com.slotsnap.membership.app.CreditService;
import com.slotsnap.membership.app.MembershipService;
import com.slotsnap.membership.infra.CreditLedgerEntity;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.TierCode;
import com.slotsnap.shared.web.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Member-facing membership endpoints. */
@RestController
@RequestMapping("/api/membership")
public class MembershipController {

  private final MembershipService memberships;
  private final MembershipEntitlements entitlements;
  private final MemberDirectory members;
  private final CreditService credits;

  public MembershipController(
      MembershipService memberships,
      MembershipEntitlements entitlements,
      MemberDirectory members,
      CreditService credits) {
    this.memberships = memberships;
    this.entitlements = entitlements;
    this.members = members;
    this.credits = credits;
  }

  @GetMapping("/tiers")
  public List<TierInfo> tiers() {
    return memberships.tiers();
  }

  @GetMapping
  public Map<String, Object> current(@AuthenticationPrincipal CurrentUser user) {
    MemberSnapshot member = requireMember(user);
    MembershipEntitlements.Entitlement entitlement = entitlements.entitlements(member.id());
    SubscriptionView subscription = memberships.activeSubscription(member.id()).orElse(null);
    return Map.of(
        "entitlement",
        entitlement,
        "subscription",
        subscription == null ? Map.of() : subscription,
        "history",
        memberships.history(member.id()));
  }

  @PostMapping("/subscribe")
  public SubscriptionView subscribe(
      @AuthenticationPrincipal CurrentUser user,
      @Valid @RequestBody SubscribeRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    MemberSnapshot member = requireMember(user);
    return memberships.subscribe(member.id(), request.tier(), idempotencyKey);
  }

  @PostMapping("/cancel")
  public SubscriptionView cancel(@AuthenticationPrincipal CurrentUser user) {
    return memberships.cancel(requireMember(user).id());
  }

  @GetMapping("/credits")
  public Map<String, Object> credits(
      @AuthenticationPrincipal CurrentUser user, @RequestParam(defaultValue = "50") int limit) {
    MemberSnapshot member = requireMember(user);
    List<Map<String, Object>> entries =
        credits.history(member.id(), limit).stream().map(MembershipController::ledgerView).toList();
    return Map.of("balance", credits.balance(member.id()), "entries", entries);
  }

  private static Map<String, Object> ledgerView(CreditLedgerEntity entry) {
    return Map.of(
        "id", entry.getId(),
        "delta", entry.getDelta(),
        "reason", entry.getReason().name(),
        "balanceAfter", entry.getBalanceAfter(),
        "createdAt", entry.getCreatedAt(),
        "period", entry.getPeriod() == null ? "" : entry.getPeriod());
  }

  private MemberSnapshot requireMember(CurrentUser user) {
    if (user.memberId() == null) {
      throw new NotFoundException("MEMBER_NOT_FOUND", "This account has no member profile");
    }
    return members.require(MemberId.of(user.memberId()));
  }

  /** Subscribe/upgrade payload. */
  public record SubscribeRequest(@NotNull TierCode tier) {}
}
