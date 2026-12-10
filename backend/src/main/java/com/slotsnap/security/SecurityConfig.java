package com.slotsnap.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slotsnap.config.AppProperties;
import com.slotsnap.identity.web.JwtAuthenticationFilter;
import com.slotsnap.shared.web.ApiError;
import com.slotsnap.shared.web.TraceContext;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless JWT security: public auth + webhook endpoints, role gates for admin/trainer routes,
 * CORS allow-list from configuration, JSON 401/403 responses and rate limiting.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  private final AppProperties properties;
  private final ObjectMapper objectMapper;

  public SecurityConfig(AppProperties properties, ObjectMapper objectMapper) {
    this.properties = properties;
    this.objectMapper = objectMapper;
  }

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http, JwtAuthenticationFilter jwtFilter, RateLimitFilter rateLimitFilter)
      throws Exception {
    http.csrf(csrf -> csrf.disable())
        .cors(Customizer.withDefaults())
        .httpBasic(basic -> basic.disable())
        .formLogin(form -> form.disable())
        .logout(logout -> logout.disable())
        .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(
                        "/api/auth/register",
                        "/api/auth/login",
                        "/api/auth/refresh",
                        "/api/auth/verify",
                        "/api/payments/webhook/**",
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/actuator/health/**",
                        "/actuator/info",
                        "/actuator/prometheus")
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/public/**",
                        "/api/facilities",
                        "/api/classes",
                        "/api/trainers/**",
                        "/api/sports",
                        "/api/availability/**",
                        "/api/stream")
                    .permitAll()
                    .requestMatchers(webUi())
                    .permitAll()
                    .requestMatchers("/api/admin/**")
                    .hasRole("ADMIN")
                    .requestMatchers("/api/trainer/**")
                    .hasAnyRole("TRAINER", "ADMIN")
                    .anyRequest()
                    .authenticated())
        .exceptionHandling(
            ex ->
                ex.authenticationEntryPoint(
                        (request, response, authException) ->
                            writeError(response, 401, "UNAUTHORIZED", "Authentication is required"))
                    .accessDeniedHandler(
                        (request, response, deniedException) ->
                            writeError(
                                response,
                                403,
                                "FORBIDDEN",
                                "You are not allowed to perform this action")))
        .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
        .addFilterAfter(rateLimitFilter, JwtAuthenticationFilter.class);
    return http.build();
  }

  /**
   * The web client is served from the same origin as the API, so its page and asset requests need
   * no token. Every backend path stays outside this matcher and keeps its own rule above or below.
   */
  private static RequestMatcher webUi() {
    return request -> "GET".equals(request.getMethod()) && !isBackendPath(request.getRequestURI());
  }

  private static boolean isBackendPath(String uri) {
    String path = uri.startsWith("/") ? uri.substring(1) : uri;
    int slash = path.indexOf('/');
    String segment = slash < 0 ? path : path.substring(0, slash);
    return segment.equals("api")
        || segment.equals("actuator")
        || segment.equals("v3")
        || segment.equals("swagger-ui")
        || segment.equals("error");
  }

  private void writeError(HttpServletResponse response, int status, String code, String message)
      throws IOException {
    response.setStatus(status);
    response.setContentType("application/json");
    objectMapper.writeValue(
        response.getOutputStream(), ApiError.of(code, message, TraceContext.currentTraceId()));
  }

  @Bean
  public CorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(properties.security().corsAllowedOrigins());
    config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(
        List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Request-Id"));
    config.setExposedHeaders(List.of("X-Request-Id", "Content-Disposition"));
    config.setAllowCredentials(true);
    config.setMaxAge(3600L);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return source;
  }
}
