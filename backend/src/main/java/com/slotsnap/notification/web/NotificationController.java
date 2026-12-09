package com.slotsnap.notification.web;

import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.notification.app.NotificationService;
import com.slotsnap.notification.infra.NotificationEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Notification center and push-token registration. */
@RestController
@RequestMapping("/api")
public class NotificationController {

  private final NotificationService notifications;

  public NotificationController(NotificationService notifications) {
    this.notifications = notifications;
  }

  @GetMapping("/notifications")
  public Map<String, Object> inbox(
      @AuthenticationPrincipal CurrentUser user, @RequestParam(defaultValue = "50") int limit) {
    List<NotificationEntity> rows = notifications.inbox(user.userId(), limit);
    return Map.of(
        "unread", notifications.unread(user.userId()),
        "items", rows.stream().map(NotificationController::view).toList());
  }

  @PostMapping("/notifications/{id}/read")
  public void markRead(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
    notifications.markRead(user.userId(), id);
  }

  @PostMapping("/notifications/read-all")
  public void markAll(@AuthenticationPrincipal CurrentUser user) {
    notifications.markAllRead(user.userId());
  }

  @PutMapping("/me/push-token")
  public void pushToken(
      @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody PushTokenRequest request) {
    notifications.updatePushToken(user.userId(), request.token());
  }

  private static Map<String, Object> view(NotificationEntity entity) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("id", entity.getId());
    map.put("template", entity.getTemplate().name());
    map.put("subject", entity.getSubject());
    map.put("body", entity.getBody());
    map.put("createdAt", entity.getCreatedAt());
    map.put("readAt", entity.getReadAt());
    map.put("payload", entity.getPayload());
    return map;
  }

  /** Push token payload. */
  public record PushTokenRequest(@NotBlank String token) {}
}
