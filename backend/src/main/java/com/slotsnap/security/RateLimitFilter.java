package com.slotsnap.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slotsnap.config.AppProperties;
import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.shared.web.ApiError;
import com.slotsnap.shared.web.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Fixed-window per-client rate limiting for the API. The key is the authenticated user id when
 * present, otherwise the client address. Exceeding the window returns 429 with the standard error
 * envelope.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

  private final int limitPerMinute;
  private final ObjectMapper objectMapper;
  private final Map<String, Window> windows = new ConcurrentHashMap<>();

  public RateLimitFilter(AppProperties properties, ObjectMapper objectMapper) {
    this.limitPerMinute = properties.security().rateLimitPerMinute();
    this.objectMapper = objectMapper;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String path = request.getRequestURI();
    if (!path.startsWith("/api/") || limitPerMinute <= 0) {
      chain.doFilter(request, response);
      return;
    }
    String key = clientKey(request);
    Window window = windows.computeIfAbsent(key, ignored -> new Window(currentMinute()));
    int count;
    synchronized (window) {
      if (window.minute != currentMinute()) {
        window.minute = currentMinute();
        window.count.set(0);
      }
      count = window.count.incrementAndGet();
    }
    if (windows.size() > 20_000) {
      windows.clear();
    }
    if (count > limitPerMinute) {
      response.setStatus(429);
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      response.setHeader("Retry-After", "60");
      objectMapper.writeValue(
          response.getOutputStream(),
          ApiError.of(
              "RATE_LIMITED",
              "Too many requests; the limit is " + limitPerMinute + " per minute",
              TraceContext.currentTraceId()));
      return;
    }
    chain.doFilter(request, response);
  }

  private String clientKey(HttpServletRequest request) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null && auth.getPrincipal() instanceof CurrentUser user) {
      return "user:" + user.userId();
    }
    String forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      return "ip:" + forwarded.split(",")[0].trim();
    }
    return "ip:" + request.getRemoteAddr();
  }

  private long currentMinute() {
    return Instant.now().getEpochSecond() / 60;
  }

  private static final class Window {
    private long minute;
    private final AtomicInteger count = new AtomicInteger();

    private Window(long minute) {
      this.minute = minute;
    }
  }
}
