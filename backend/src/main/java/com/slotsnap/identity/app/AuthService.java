package com.slotsnap.identity.app;

import com.slotsnap.config.AppProperties;
import com.slotsnap.identity.domain.Role;
import com.slotsnap.identity.infra.RefreshTokenEntity;
import com.slotsnap.identity.infra.RefreshTokenRepository;
import com.slotsnap.identity.infra.UserEntity;
import com.slotsnap.identity.infra.UserRepository;
import com.slotsnap.membership.api.MemberDirectory;
import com.slotsnap.membership.api.MemberSnapshot;
import com.slotsnap.membership.app.MembershipService;
import com.slotsnap.shared.domain.IntegrityException;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.UserId;
import com.slotsnap.shared.web.NotFoundException;
import com.slotsnap.shared.web.UnprocessableRequestException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registration, login with lockout, refresh-token rotation, email verification and logout.
 *
 * <p>Registration creates the account, the member record and a 30-day trial membership in one
 * transaction so a new member can book immediately.
 */
@Service
public class AuthService {

  private static final Logger log = LoggerFactory.getLogger(AuthService.class);
  private static final SecureRandom RANDOM = new SecureRandom();

  private final UserRepository users;
  private final RefreshTokenRepository refreshTokens;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final MemberDirectory members;
  private final MembershipService memberships;
  private final AppProperties properties;

  public AuthService(
      UserRepository users,
      RefreshTokenRepository refreshTokens,
      PasswordEncoder passwordEncoder,
      JwtService jwtService,
      MemberDirectory members,
      MembershipService memberships,
      AppProperties properties) {
    this.users = users;
    this.refreshTokens = refreshTokens;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.members = members;
    this.memberships = memberships;
    this.properties = properties;
  }

  /** Registers a member, creates their member record and starts the trial membership. */
  @Transactional
  public AuthResult register(
      String email, String rawPassword, String fullName, String phone, String timezone) {
    String normalised = email.trim().toLowerCase();
    if (users.existsByEmailIgnoreCase(normalised)) {
      throw new UnprocessableRequestException("EMAIL_TAKEN", "That email is already registered");
    }
    UserEntity user = new UserEntity();
    user.setEmail(normalised);
    user.setPasswordHash(passwordEncoder.encode(rawPassword));
    user.setFullName(fullName.trim());
    user.setRole(Role.MEMBER);
    user.setTimezone(timezone == null || timezone.isBlank() ? "Asia/Kolkata" : timezone);
    user.setVerificationToken(newVerificationToken());
    user.setVerificationExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
    users.save(user);

    MemberId memberId = members.onboard(UserId.of(user.getId()), phone);
    memberships.startTrial(memberId);

    return issue(user, memberId, exposeToken() ? user.getVerificationToken() : null);
  }

  /** Authenticates a user, applying the configured lockout after repeated failures. */
  @Transactional
  public AuthResult login(String email, String rawPassword) {
    UserEntity user =
        users
            .findByEmailIgnoreCase(email.trim())
            .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
    Instant now = Instant.now();
    if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
      throw new AccountLockedException(user.getLockedUntil());
    }
    if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
      registerFailedAttempt(user, now);
      throw new BadCredentialsException("Invalid email or password");
    }
    user.setFailedLoginAttempts(0);
    user.setLockedUntil(null);
    users.save(user);
    UUID memberId =
        members
            .findByUserId(UserId.of(user.getId()))
            .map(MemberSnapshot::id)
            .map(MemberId::value)
            .orElse(null);
    return issue(user, memberId == null ? null : MemberId.of(memberId), null);
  }

  /** Rotates a refresh token: the old one is revoked, a new pair is returned. */
  @Transactional
  public AuthResult refresh(String refreshToken) {
    String hash = sha256(refreshToken);
    RefreshTokenEntity stored =
        refreshTokens
            .findByTokenHash(hash)
            .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));
    if (stored.isRevoked() || stored.getExpiresAt().isBefore(Instant.now())) {
      throw new BadCredentialsException("Refresh token expired");
    }
    stored.setRevoked(true);
    refreshTokens.save(stored);
    UserEntity user =
        users
            .findById(stored.getUserId())
            .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "User no longer exists"));
    UUID memberId =
        members
            .findByUserId(UserId.of(user.getId()))
            .map(MemberSnapshot::id)
            .map(MemberId::value)
            .orElse(null);
    return issue(user, memberId == null ? null : MemberId.of(memberId), null);
  }

  /** Revokes all refresh tokens of the user. */
  @Transactional
  public void logout(UUID userId) {
    refreshTokens.deleteByUserId(userId);
  }

  /** Marks the email verified when the token is valid and not expired. */
  @Transactional
  public void verifyEmail(String token) {
    UserEntity user =
        users
            .findByVerificationToken(token)
            .orElseThrow(
                () ->
                    new UnprocessableRequestException(
                        "INVALID_VERIFICATION_TOKEN",
                        "Verification link is invalid or already used"));
    if (user.getVerificationExpiresAt() != null
        && user.getVerificationExpiresAt().isBefore(Instant.now())) {
      throw new UnprocessableRequestException(
          "VERIFICATION_EXPIRED", "Verification link expired; request a new one");
    }
    user.setEmailVerified(true);
    user.setVerificationToken(null);
    user.setVerificationExpiresAt(null);
    users.save(user);
  }

  /** Issues a fresh verification token for an authenticated user. */
  @Transactional
  public String resendVerification(UUID userId) {
    UserEntity user =
        users
            .findById(userId)
            .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "User not found"));
    if (user.isEmailVerified()) {
      throw new UnprocessableRequestException("ALREADY_VERIFIED", "Email is already verified");
    }
    user.setVerificationToken(newVerificationToken());
    user.setVerificationExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
    users.save(user);
    return exposeToken() ? user.getVerificationToken() : null;
  }

  public UserEntity requireUser(UUID userId) {
    return users
        .findById(userId)
        .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "User not found"));
  }

  public UUID memberIdOf(UUID userId) {
    return members
        .findByUserId(UserId.of(userId))
        .map(MemberSnapshot::id)
        .map(MemberId::value)
        .orElse(null);
  }

  private void registerFailedAttempt(UserEntity user, Instant now) {
    int attempts = user.getFailedLoginAttempts() + 1;
    user.setFailedLoginAttempts(attempts);
    if (attempts >= properties.security().maxFailedLogins()) {
      user.setLockedUntil(now.plus(properties.security().lockoutMinutes(), ChronoUnit.MINUTES));
      log.warn(
          "Account {} locked until {} after {} failed logins",
          user.getEmail(),
          user.getLockedUntil(),
          attempts);
    }
    users.save(user);
  }

  private AuthResult issue(UserEntity user, MemberId memberId, String verificationToken) {
    String access =
        jwtService.issueAccessToken(
            user.getId(),
            user.getEmail(),
            user.getRole(),
            memberId == null ? null : memberId.value());
    String refresh = newRefreshToken();
    RefreshTokenEntity token = new RefreshTokenEntity();
    token.setUserId(user.getId());
    token.setTokenHash(sha256(refresh));
    token.setExpiresAt(Instant.now().plus(jwtService.refreshTtl()));
    refreshTokens.save(token);
    return new AuthResult(
        access,
        refresh,
        jwtService.accessTtl().toSeconds(),
        user.getId(),
        memberId == null ? null : memberId.value(),
        user.getEmail(),
        user.getFullName(),
        user.getRole().name(),
        user.isEmailVerified(),
        verificationToken);
  }

  private boolean exposeToken() {
    return properties.security().exposeVerificationToken();
  }

  private static String newVerificationToken() {
    byte[] bytes = new byte[24];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private static String newRefreshToken() {
    byte[] bytes = new byte[48];
    RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  static String sha256(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IntegrityException("SHA-256 is required", e);
    }
  }
}
