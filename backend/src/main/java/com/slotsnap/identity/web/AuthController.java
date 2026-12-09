package com.slotsnap.identity.web;

import com.slotsnap.identity.api.UserDirectory;
import com.slotsnap.identity.app.AuthResult;
import com.slotsnap.identity.app.AuthService;
import com.slotsnap.identity.infra.UserEntity;
import com.slotsnap.shared.web.UnprocessableRequestException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Authentication endpoints: register, login, refresh, logout, verify, me. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;
  private final UserDirectory userDirectory;

  public AuthController(AuthService authService, UserDirectory userDirectory) {
    this.authService = authService;
    this.userDirectory = userDirectory;
  }

  @PostMapping("/register")
  public ResponseEntity<AuthResult> register(@Valid @RequestBody RegisterRequest request) {
    AuthResult result =
        authService.register(
            request.email(),
            request.password(),
            request.fullName(),
            request.phone(),
            request.timezone());
    return ResponseEntity.status(HttpStatus.CREATED).body(result);
  }

  @PostMapping("/login")
  public AuthResult login(@Valid @RequestBody LoginRequest request) {
    try {
      return authService.login(request.email(), request.password());
    } catch (BadCredentialsException bad) {
      throw new UnprocessableRequestException("INVALID_CREDENTIALS", "Invalid email or password");
    }
  }

  @PostMapping("/refresh")
  public AuthResult refresh(@Valid @RequestBody RefreshRequest request) {
    try {
      return authService.refresh(request.refreshToken());
    } catch (BadCredentialsException bad) {
      throw new UnprocessableRequestException(
          "INVALID_REFRESH_TOKEN", "Your session expired; please sign in again");
    }
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(@AuthenticationPrincipal CurrentUser user) {
    authService.logout(user.userId());
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/me")
  public Map<String, Object> me(@AuthenticationPrincipal CurrentUser user) {
    UserEntity entity = authService.requireUser(user.userId());
    return Map.of(
        "id", entity.getId(),
        "email", entity.getEmail(),
        "fullName", entity.getFullName(),
        "role", entity.getRole().name(),
        "emailVerified", entity.isEmailVerified(),
        "timezone", entity.getTimezone());
  }

  @PostMapping("/verify")
  public ResponseEntity<Void> verify(@RequestParam("token") String token) {
    authService.verifyEmail(token);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/resend-verification")
  public Map<String, String> resend(@AuthenticationPrincipal CurrentUser user) {
    String token = authService.resendVerification(user.userId());
    return token == null ? Map.of("status", "sent") : Map.of("status", "sent", "token", token);
  }

  /** Register payload. */
  public record RegisterRequest(
      @NotBlank @Email String email,
      @NotBlank
          @Size(min = 8, max = 72)
          @Pattern(
              regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
              message = "Password must contain at least one letter and one digit")
          String password,
      @NotBlank @Size(max = 120) String fullName,
      @Size(max = 30) String phone,
      String timezone) {}

  /** Login payload. */
  public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}

  /** Refresh payload. */
  public record RefreshRequest(@NotBlank String refreshToken) {}
}
