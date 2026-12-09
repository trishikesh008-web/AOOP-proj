package com.slotsnap.membership.domain;

/** Why a credit ledger entry exists. */
public enum CreditReason {
  MONTHLY_GRANT,
  CLASS_REDEMPTION,
  REFUND,
  PROMOTION_REVERSAL,
  ADMIN_ADJUSTMENT
}
