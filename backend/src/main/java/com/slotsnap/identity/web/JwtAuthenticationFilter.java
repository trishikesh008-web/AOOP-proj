package com.slotsnap.identity.web;

import com.slotsnap.identity.app.JwtService;
import com.slotsnap.identity.domain.Role;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Reads the bearer token and populates the security context with a {@link CurrentUser}. */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private final JwtService jwtService;

  public JwtAuthenticationFilter(JwtService jwtService) {
    this.jwtService = jwtService;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String header = request.getHeader("Authorization");
    if (header != null
        && header.startsWith("Bearer ")
        && SecurityContextHolder.getContext().getAuthentication() == null) {
      String token = header.substring(7).trim();
      Optional<Claims> claims = jwtService.verifyAccessToken(token);
      claims.ifPresent(
          c -> {
            try {
              Role role = Role.valueOf(c.get("role", String.class));
              String memberClaim = c.get("memberId", String.class);
              CurrentUser principal =
                  new CurrentUser(
                      UUID.fromString(c.getSubject()),
                      c.get("email", String.class),
                      role,
                      memberClaim == null ? null : UUID.fromString(memberClaim));
              var authentication =
                  new UsernamePasswordAuthenticationToken(
                      principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name())));
              authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
              SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (IllegalArgumentException ignored) {
              SecurityContextHolder.clearContext();
            }
          });
    }
    chain.doFilter(request, response);
  }
}
