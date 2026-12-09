package com.slotsnap.notification.app;

import com.slotsnap.config.AppProperties;
import com.slotsnap.notification.domain.NotificationChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * SMTP channel (MailHog in development, any SMTP relay in production). A delivery failure is
 * reported as a status, never thrown.
 */
@Component
public class EmailChannel implements NotificationChannel {

  private static final Logger log = LoggerFactory.getLogger(EmailChannel.class);

  private final JavaMailSender mailSender;
  private final AppProperties properties;

  public EmailChannel(JavaMailSender mailSender, AppProperties properties) {
    this.mailSender = mailSender;
    this.properties = properties;
  }

  @Override
  public String name() {
    return "EMAIL";
  }

  @Override
  public DeliveryResult send(Message message) {
    if (!properties.notifications().emailEnabled()) {
      return DeliveryResult.skipped("Email channel disabled");
    }
    if (message.recipient() == null || message.recipient().isBlank()) {
      return DeliveryResult.skipped("No email address");
    }
    try {
      SimpleMailMessage mail = new SimpleMailMessage();
      mail.setFrom(properties.notifications().from());
      mail.setTo(message.recipient());
      mail.setSubject("[SlotSnap] " + message.subject());
      mail.setText(message.body());
      mailSender.send(mail);
      return DeliveryResult.sent();
    } catch (MailException e) {
      log.warn("Email delivery to {} failed: {}", message.recipient(), e.getMessage());
      return DeliveryResult.failed(e.getMessage());
    }
  }
}
