package com.slotsnap.booking.web;

import com.slotsnap.identity.app.JwtService;
import com.slotsnap.realtime.SseHub;
import com.slotsnap.shared.web.NotAuthenticatedException;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Server-Sent Events stream for live availability and personal updates.
 *
 * <p>Browser {@code EventSource} cannot send an Authorization header, so the access token is passed
 * as a query parameter and verified here; the endpoint itself is permitted in the security chain.
 */
@RestController
public class StreamController {

  private final SseHub hub;
  private final JwtService jwtService;

  public StreamController(SseHub hub, JwtService jwtService) {
    this.hub = hub;
    this.jwtService = jwtService;
  }

  @GetMapping(value = "/api/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public SseEmitter stream(@RequestParam("token") String token, HttpServletResponse response) {
    Claims claims =
        jwtService
            .verifyAccessToken(token)
            .orElseThrow(() -> new NotAuthenticatedException("Invalid or expired stream token"));
    response.setHeader("Cache-Control", "no-cache");
    response.setHeader("X-Accel-Buffering", "no");
    return hub.subscribe(UUID.fromString(claims.getSubject()));
  }
}
