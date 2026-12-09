package com.slotsnap.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Server-Sent Events hub for live availability, waitlist position and booking updates.
 *
 * <p>Emitters are per authenticated user; availability changes are broadcast to everyone while
 * personal events go only to the owning member. A keep-alive comment every 20 seconds stops proxies
 * from dropping idle connections.
 */
@Component
public class SseHub {

  private static final Logger log = LoggerFactory.getLogger(SseHub.class);
  private static final long TIMEOUT_MS = Duration.ofMinutes(30).toMillis();

  private final Map<UUID, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();
  private final ObjectMapper objectMapper;

  public SseHub(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public SseEmitter subscribe(UUID userId) {
    SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
    emitters.computeIfAbsent(userId, id -> new CopyOnWriteArrayList<>()).add(emitter);
    Runnable cleanup = () -> remove(userId, emitter);
    emitter.onCompletion(cleanup);
    emitter.onTimeout(cleanup);
    emitter.onError(error -> cleanup.run());
    try {
      emitter.send(
          SseEmitter.event()
              .name("connected")
              .data(objectMapper.writeValueAsString(Map.of("userId", userId.toString()))));
    } catch (Exception e) {
      cleanup.run();
    }
    return emitter;
  }

  /** Sends an event to every connected client. */
  public void broadcast(String eventName, Object payload) {
    String json;
    try {
      json = objectMapper.writeValueAsString(payload);
    } catch (Exception e) {
      log.warn("Cannot serialise SSE payload for {}", eventName, e);
      return;
    }
    emitters.forEach(
        (userId, list) -> list.forEach(emitter -> send(emitter, userId, eventName, json)));
  }

  /** Sends an event to one user's connections only. */
  public void sendTo(UUID userId, String eventName, Object payload) {
    List<SseEmitter> list = emitters.get(userId);
    if (list == null || list.isEmpty()) {
      return;
    }
    String json;
    try {
      json = objectMapper.writeValueAsString(payload);
    } catch (Exception e) {
      log.warn("Cannot serialise SSE payload for {}", eventName, e);
      return;
    }
    list.forEach(emitter -> send(emitter, userId, eventName, json));
  }

  public int connectedUsers() {
    return emitters.size();
  }

  @Scheduled(fixedRate = 20_000)
  public void keepAlive() {
    emitters.forEach(
        (userId, list) ->
            list.forEach(
                emitter -> {
                  try {
                    emitter.send(SseEmitter.event().comment("keep-alive"));
                  } catch (Exception e) {
                    drop(userId, emitter);
                  }
                }));
  }

  private void send(SseEmitter emitter, UUID userId, String eventName, String json) {
    try {
      emitter.send(SseEmitter.event().name(eventName).data(json));
    } catch (Exception e) {
      // The browser is gone; unregister the emitter without completing an already failed response.
      drop(userId, emitter);
    }
  }

  private void remove(UUID userId, SseEmitter emitter) {
    drop(userId, emitter);
    try {
      emitter.complete();
    } catch (Exception ignored) {
      // already closed
    }
  }

  /** Unregisters an emitter whose connection has failed; the container closes the response. */
  private void drop(UUID userId, SseEmitter emitter) {
    List<SseEmitter> list = emitters.get(userId);
    if (list != null) {
      list.remove(emitter);
      if (list.isEmpty()) {
        emitters.remove(userId);
      }
    }
  }
}
