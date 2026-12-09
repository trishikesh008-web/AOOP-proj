package com.slotsnap.notification.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slotsnap.membership.api.MemberDirectory;
import com.slotsnap.membership.api.MemberSnapshot;
import com.slotsnap.notification.domain.NotificationChannel;
import com.slotsnap.notification.domain.NotificationTemplate;
import com.slotsnap.notification.infra.NotificationEntity;
import com.slotsnap.notification.infra.NotificationRepository;
import com.slotsnap.shared.domain.MemberId;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates and delivers notifications across in-app, email and push channels, honouring the member's
 * channel preferences and deduplicating by an explicit key.
 */
@Service
public class NotificationService {

  private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

  private final NotificationRepository repository;
  private final MemberDirectory members;
  private final com.slotsnap.identity.infra.UserRepository users;
  private final List<NotificationChannel> channels;
  private final ObjectMapper objectMapper;

  public NotificationService(
      NotificationRepository repository,
      MemberDirectory members,
      com.slotsnap.identity.infra.UserRepository users,
      List<NotificationChannel> channels,
      ObjectMapper objectMapper) {
    this.repository = repository;
    this.members = members;
    this.users = users;
    this.channels = channels;
    this.objectMapper = objectMapper;
  }

  /** Sends a notification to a member across all enabled channels. */
  @Transactional
  public void notifyMember(
      MemberId memberId,
      NotificationTemplate template,
      String subject,
      String body,
      String dedupeKey,
      Map<String, Object> data) {
    MemberSnapshot member = members.require(memberId);
    for (NotificationChannel channel : channels) {
      if ("EMAIL".equals(channel.name()) && !member.emailOptIn()) {
        continue;
      }
      if ("PUSH".equals(channel.name()) && !member.pushOptIn()) {
        continue;
      }
      String key = dedupeKey == null ? null : dedupeKey + ":" + channel.name();
      if (key != null && repository.existsByDedupeKey(key)) {
        continue;
      }
      NotificationEntity entity = new NotificationEntity();
      entity.setUserId(member.userId().value());
      entity.setChannel(channel.name());
      entity.setTemplate(template);
      entity.setSubject(subject);
      entity.setBody(body);
      entity.setDedupeKey(key);
      entity.setPayload(objectMapper.valueToTree(data == null ? Map.of() : data));
      String recipient = recipientFor(channel, member);
      try {
        NotificationChannel.DeliveryResult result =
            channel.send(
                new NotificationChannel.Message(
                    member.userId().value(),
                    recipient,
                    subject,
                    body,
                    template,
                    data == null ? Map.of() : data));
        entity.setStatus(result.status());
      } catch (RuntimeException e) {
        entity.setStatus("FAILED");
        log.warn("Notification via {} failed: {}", channel.name(), e.getMessage());
      }
      try {
        repository.save(entity);
      } catch (DataIntegrityViolationException duplicate) {
        log.debug("Duplicate notification skipped for key {}", key);
      }
    }
  }

  /** Sends a notification to a user id without a member profile (trainers/admins). */
  @Transactional
  public void notifyUser(
      java.util.UUID userId,
      NotificationTemplate template,
      String subject,
      String body,
      String dedupeKey) {
    NotificationEntity entity = new NotificationEntity();
    entity.setUserId(userId);
    entity.setChannel("IN_APP");
    entity.setTemplate(template);
    entity.setSubject(subject);
    entity.setBody(body);
    entity.setDedupeKey(dedupeKey);
    entity.setStatus("SENT");
    entity.setPayload(objectMapper.valueToTree(Map.of()));
    repository.save(entity);
  }

  /** Stores the Expo push token for a user; a missing user is a typed not-found error. */
  @Transactional
  public void updatePushToken(java.util.UUID userId, String token) {
    com.slotsnap.identity.infra.UserEntity user =
        users
            .findById(userId)
            .orElseThrow(
                () ->
                    new com.slotsnap.shared.web.NotFoundException(
                        "USER_NOT_FOUND", "User not found"));
    user.setExpoPushToken(token);
    users.save(user);
  }

  public List<NotificationEntity> inbox(java.util.UUID userId, int limit) {
    return repository
        .findByUserIdOrderByCreatedAtDesc(
            userId,
            org.springframework.data.domain.PageRequest.of(0, Math.max(1, Math.min(limit, 100))))
        .stream()
        .filter(n -> "IN_APP".equals(n.getChannel()))
        .toList();
  }

  public long unread(java.util.UUID userId) {
    return repository.countByUserIdAndReadAtIsNull(userId);
  }

  @Transactional
  public void markRead(java.util.UUID userId, java.util.UUID notificationId) {
    repository
        .findById(notificationId)
        .filter(n -> n.getUserId().equals(userId))
        .ifPresent(
            n -> {
              n.setReadAt(java.time.Instant.now());
              repository.save(n);
            });
  }

  @Transactional
  public void markAllRead(java.util.UUID userId) {
    repository
        .findByUserIdOrderByCreatedAtDesc(
            userId, org.springframework.data.domain.PageRequest.of(0, 500))
        .forEach(
            n -> {
              if (n.getReadAt() == null) {
                n.setReadAt(java.time.Instant.now());
                repository.save(n);
              }
            });
  }

  private static String recipientFor(NotificationChannel channel, MemberSnapshot member) {
    if ("EMAIL".equals(channel.name())) {
      return member.email();
    }
    if ("PUSH".equals(channel.name())) {
      return member.pushToken();
    }
    return null;
  }
}
