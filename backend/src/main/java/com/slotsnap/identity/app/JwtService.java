package com.slotsnap.identity.app;

import com.slotsnap.config.AppProperties;
import com.slotsnap.identity.domain.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/** Issues and verifies HS256 access tokens. Refresh tokens are opaque random strings. */
@Service
public class JwtService {

  private final SecretKey key;
  private final AppProperties.Security config;

  public JwtService(AppProperties properties) {
    this.config = properties.security();
    this.key = Keys.hmacShaKeyFor(config.jwtSecret().getBytes(StandardCharsets.UTF_8));
  }

  public String issueAccessToken(UUID userId, String email, Role role, UUID memberId) {
    Instant now = Instant.now();
    var builder =
        Jwts.builder()
            .issuer(config.issuer())
            .subject(userId.toString())
            .claim("email", email)
            .claim("role", role.name())
            .claim("type", "access")
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusSeconds(config.accessTtlSeconds())));
    if (memberId != null) {
      builder.claim("memberId", memberId.toString());
    }
    return builder.signWith(key).compact();
  }

  /** Verifies signature, issuer, expiry and token type. */
  public Optional<Claims> verifyAccessToken(String token) {
    try {
      Claims claims =
          Jwts.parser()
              .verifyWith(key)
              .requireIssuer(config.issuer())
              .build()
              .parseSignedClaims(token)
              .getPayload();
      if (!"access".equals(claims.get("type", String.class))) {
        return Optional.empty();
      }
      return Optional.of(claims);
    } catch (JwtException | IllegalArgumentException ex) {
      return Optional.empty();
    }
  }

  public Duration accessTtl() {
    return Duration.ofSeconds(config.accessTtlSeconds());
  }

  public Duration refreshTtl() {
    return Duration.ofSeconds(config.refreshTtlSeconds());
  }
}
