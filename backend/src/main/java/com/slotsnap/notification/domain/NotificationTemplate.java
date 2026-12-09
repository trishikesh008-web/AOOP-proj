package com.slotsnap.notification.domain;

/** Notification templates used by the business events. */
public enum NotificationTemplate {
  BOOKING_CONFIRMED,
  PAYMENT_HOLD,
  PAYMENT_FAILED,
  PAYMENT_DUE,
  BOOKING_CANCELLED_REFUND,
  REFUND_ISSUED,
  WAITLIST_JOINED,
  WAITLIST_PROMOTED,
  HOLD_EXPIRING,
  CLASS_CANCELLED,
  MEMBERSHIP_EXPIRING,
  WELCOME
}
