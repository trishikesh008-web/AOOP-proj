-- SlotSnap initial schema.
-- Four bounded contexts share one database but own disjoint tables:
--   facility: facility, court, maintenance_block, trainer, trainer_availability,
--             trainer_session, fitness_class
--   booking:  booking, class_enrollment, waitlist_entry, pricing_rule
--   membership: member, subscription, credit_ledger, tier_benefit
--   payments: payment, refund, webhook_event
-- shared infrastructure: app_user, refresh_token, notification, audit_log,
--             outbox_event, outbox_dead_letter, processed_event.

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ---------------------------------------------------------------- identity ----
CREATE TABLE app_user (
  id                     uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email                  varchar(255) NOT NULL UNIQUE,
  password_hash          varchar(100) NOT NULL,
  full_name              varchar(120) NOT NULL,
  role                   varchar(16)  NOT NULL CHECK (role IN ('MEMBER', 'TRAINER', 'ADMIN')),
  email_verified         boolean      NOT NULL DEFAULT false,
  verification_token     varchar(64),
  verification_expires_at timestamptz,
  failed_login_attempts  integer      NOT NULL DEFAULT 0 CHECK (failed_login_attempts >= 0),
  locked_until           timestamptz,
  timezone               varchar(64)  NOT NULL DEFAULT 'Asia/Kolkata',
  expo_push_token        varchar(255),
  created_at             timestamptz  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX app_user_verification_token ON app_user (verification_token)
  WHERE verification_token IS NOT NULL;

CREATE TABLE refresh_token (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  token_hash  varchar(64) NOT NULL UNIQUE,
  expires_at  timestamptz NOT NULL,
  revoked     boolean     NOT NULL DEFAULT false,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refresh_token_user ON refresh_token (user_id);

-- -------------------------------------------------------------- membership ----
CREATE TABLE member (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id      uuid NOT NULL UNIQUE REFERENCES app_user (id) ON DELETE CASCADE,
  phone        varchar(30),
  email_opt_in boolean NOT NULL DEFAULT true,
  push_opt_in  boolean NOT NULL DEFAULT true,
  joined_at    timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE tier_benefit (
  tier                     varchar(10) PRIMARY KEY CHECK (tier IN ('BASIC', 'PREMIUM', 'ELITE')),
  booking_window_days      integer      NOT NULL CHECK (booking_window_days > 0),
  discount_percent         integer      NOT NULL CHECK (discount_percent BETWEEN 0 AND 100),
  monthly_credits          integer      NOT NULL CHECK (monthly_credits >= 0),
  max_active_bookings      integer      NOT NULL CHECK (max_active_bookings > 0),
  allows_personal_training boolean      NOT NULL DEFAULT false,
  monthly_price            numeric(10, 2) NOT NULL CHECK (monthly_price >= 0),
  updated_at               timestamptz  NOT NULL DEFAULT now()
);

INSERT INTO tier_benefit (tier, booking_window_days, discount_percent, monthly_credits,
                          max_active_bookings, allows_personal_training, monthly_price)
VALUES ('BASIC', 3, 0, 0, 5, false, 999.00),
       ('PREMIUM', 7, 10, 4, 10, false, 1999.00),
       ('ELITE', 14, 20, 8, 20, true, 3499.00);

CREATE TABLE subscription (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  member_id   uuid        NOT NULL REFERENCES member (id) ON DELETE CASCADE,
  tier        varchar(10) NOT NULL CHECK (tier IN ('BASIC', 'PREMIUM', 'ELITE')),
  status      varchar(12) NOT NULL CHECK (status IN ('ACTIVE', 'CANCELLED', 'EXPIRED')),
  started_at  timestamptz NOT NULL,
  expires_at  timestamptz NOT NULL,
  price_paid  numeric(10, 2) NOT NULL DEFAULT 0,
  cancelled_at timestamptz,
  version     bigint      NOT NULL DEFAULT 0,
  CONSTRAINT subscription_period CHECK (expires_at > started_at)
);
-- A member can hold only one active subscription at a time.
CREATE UNIQUE INDEX subscription_one_active ON subscription (member_id) WHERE status = 'ACTIVE';
CREATE INDEX subscription_expiry ON subscription (expires_at) WHERE status = 'ACTIVE';

CREATE TABLE credit_ledger (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  member_id     uuid        NOT NULL REFERENCES member (id) ON DELETE CASCADE,
  delta         integer     NOT NULL,
  reason        varchar(24) NOT NULL CHECK (reason IN ('MONTHLY_GRANT', 'CLASS_REDEMPTION', 'REFUND', 'PROMOTION_REVERSAL', 'ADMIN_ADJUSTMENT')),
  booking_id    uuid,
  period        varchar(7),
  balance_after integer     NOT NULL CHECK (balance_after >= 0),
  created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX credit_ledger_member ON credit_ledger (member_id, created_at DESC);
-- One monthly grant per member per calendar month.
CREATE UNIQUE INDEX credit_ledger_monthly_grant ON credit_ledger (member_id, period)
  WHERE reason = 'MONTHLY_GRANT';
-- A credit can only be redeemed once per booking.
CREATE UNIQUE INDEX credit_ledger_redemption ON credit_ledger (booking_id)
  WHERE reason = 'CLASS_REDEMPTION';

-- ---------------------------------------------------------------- facility ----
CREATE TABLE facility (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name       varchar(120) NOT NULL,
  address    varchar(255) NOT NULL,
  city       varchar(80)  NOT NULL,
  timezone   varchar(64)  NOT NULL DEFAULT 'Asia/Kolkata',
  opens_at   time         NOT NULL DEFAULT '06:00',
  closes_at  time         NOT NULL DEFAULT '23:00',
  active     boolean      NOT NULL DEFAULT true,
  created_at timestamptz  NOT NULL DEFAULT now(),
  CONSTRAINT facility_hours CHECK (closes_at > opens_at)
);

CREATE TABLE court (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  facility_id uuid        NOT NULL REFERENCES facility (id) ON DELETE CASCADE,
  name        varchar(80) NOT NULL,
  sport       varchar(24) NOT NULL,
  base_price  numeric(10, 2) NOT NULL CHECK (base_price >= 0),
  active      boolean     NOT NULL DEFAULT true,
  version     bigint      NOT NULL DEFAULT 0,
  UNIQUE (facility_id, name)
);
CREATE INDEX court_facility ON court (facility_id) WHERE active;

CREATE TABLE maintenance_block (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  court_id   uuid        NOT NULL REFERENCES court (id) ON DELETE CASCADE,
  starts_at  timestamptz NOT NULL,
  ends_at    timestamptz NOT NULL,
  reason     varchar(200) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT maintenance_period CHECK (ends_at > starts_at)
);
CREATE INDEX maintenance_court_period ON maintenance_block (court_id, starts_at, ends_at);

CREATE TABLE trainer (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id      uuid UNIQUE REFERENCES app_user (id) ON DELETE SET NULL,
  display_name varchar(120) NOT NULL,
  bio          text,
  sport        varchar(24) NOT NULL DEFAULT 'TENNIS',
  hourly_rate  numeric(10, 2) NOT NULL DEFAULT 0 CHECK (hourly_rate >= 0),
  active       boolean      NOT NULL DEFAULT true,
  created_at   timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE trainer_availability (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  trainer_id uuid        NOT NULL REFERENCES trainer (id) ON DELETE CASCADE,
  starts_at  timestamptz NOT NULL,
  ends_at    timestamptz NOT NULL,
  CONSTRAINT availability_period CHECK (ends_at > starts_at)
);
ALTER TABLE trainer_availability
  ADD CONSTRAINT availability_no_overlap
  EXCLUDE USING gist (trainer_id WITH =, tstzrange(starts_at, ends_at) WITH &&);

CREATE TABLE fitness_class (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  facility_id uuid        NOT NULL REFERENCES facility (id) ON DELETE CASCADE,
  court_id    uuid        REFERENCES court (id) ON DELETE SET NULL,
  trainer_id  uuid        REFERENCES trainer (id) ON DELETE SET NULL,
  title       varchar(120) NOT NULL,
  description text,
  sport       varchar(24) NOT NULL,
  starts_at   timestamptz NOT NULL,
  ends_at     timestamptz NOT NULL,
  capacity    integer     NOT NULL CHECK (capacity > 0),
  seats_taken integer     NOT NULL DEFAULT 0,
  base_price  numeric(10, 2) NOT NULL CHECK (base_price >= 0),
  status      varchar(12) NOT NULL DEFAULT 'SCHEDULED'
                        CHECK (status IN ('SCHEDULED', 'CANCELLED', 'COMPLETED')),
  version     bigint      NOT NULL DEFAULT 0,
  CONSTRAINT class_period CHECK (ends_at > starts_at),
  -- Invariant: attendance can never exceed capacity.
  CONSTRAINT class_capacity_respected CHECK (seats_taken >= 0 AND seats_taken <= capacity)
);
CREATE INDEX fitness_class_start ON fitness_class (starts_at) WHERE status = 'SCHEDULED';
CREATE INDEX fitness_class_trainer ON fitness_class (trainer_id, starts_at);

-- ---------------------------------------------------------------- booking ----
CREATE TABLE booking (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  reference       varchar(20)  NOT NULL UNIQUE,
  member_id       uuid         NOT NULL REFERENCES member (id),
  kind            varchar(10)  NOT NULL CHECK (kind IN ('COURT', 'CLASS', 'PT')),
  court_id        uuid         REFERENCES court (id),
  class_id        uuid         REFERENCES fitness_class (id),
  trainer_id      uuid         REFERENCES trainer (id),
  slot_start      timestamptz  NOT NULL,
  slot_end        timestamptz  NOT NULL,
  status          varchar(20)  NOT NULL
                    CHECK (status IN ('REQUESTED', 'PENDING_PAYMENT', 'CONFIRMED', 'COMPLETED',
                                      'CANCELLED', 'EXPIRED', 'NO_SHOW')),
  base_amount     numeric(10, 2) NOT NULL,
  strategy        varchar(16)  NOT NULL,
  multiplier      numeric(4, 2) NOT NULL,
  tier            varchar(10)  NOT NULL,
  discount_percent integer     NOT NULL,
  discount_amount numeric(10, 2) NOT NULL,
  credit_applied  boolean      NOT NULL DEFAULT false,
  amount          numeric(10, 2) NOT NULL CHECK (amount >= 0),
  currency        varchar(3)      NOT NULL DEFAULT 'INR',
  price_breakdown jsonb        NOT NULL,
  idempotency_key varchar(100),
  hold_expires_at timestamptz,
  version         bigint       NOT NULL DEFAULT 0,
  created_at      timestamptz  NOT NULL DEFAULT now(),
  updated_at      timestamptz  NOT NULL DEFAULT now(),
  cancelled_at    timestamptz,
  refund_amount   numeric(10, 2),
  CONSTRAINT booking_target CHECK (
    (kind = 'COURT' AND court_id IS NOT NULL AND class_id IS NULL AND trainer_id IS NULL) OR
    (kind = 'CLASS' AND class_id IS NOT NULL AND court_id IS NULL AND trainer_id IS NULL) OR
    (kind = 'PT' AND trainer_id IS NOT NULL AND court_id IS NULL AND class_id IS NULL)),
  CONSTRAINT booking_period CHECK (slot_end > slot_start)
);
-- Database-level double-booking prevention for courts (active bookings only).
ALTER TABLE booking
  ADD CONSTRAINT booking_court_no_overlap
  EXCLUDE USING gist (court_id WITH =, tstzrange(slot_start, slot_end) WITH &&)
  WHERE (kind = 'COURT' AND status IN ('REQUESTED', 'PENDING_PAYMENT', 'CONFIRMED', 'COMPLETED'));
-- A member cannot hold two overlapping bookings (courts or classes).
ALTER TABLE booking
  ADD CONSTRAINT booking_member_no_overlap
  EXCLUDE USING gist (member_id WITH =, tstzrange(slot_start, slot_end) WITH &&)
  WHERE (status IN ('REQUESTED', 'PENDING_PAYMENT', 'CONFIRMED', 'COMPLETED'));
CREATE UNIQUE INDEX booking_idempotency ON booking (member_id, idempotency_key)
  WHERE idempotency_key IS NOT NULL;
CREATE UNIQUE INDEX booking_class_member_active ON booking (class_id, member_id)
  WHERE kind = 'CLASS' AND status IN ('REQUESTED', 'PENDING_PAYMENT', 'CONFIRMED', 'COMPLETED');
CREATE INDEX booking_member_history ON booking (member_id, slot_start DESC);
CREATE INDEX booking_expiry ON booking (hold_expires_at) WHERE status = 'PENDING_PAYMENT';

CREATE TABLE trainer_session (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  trainer_id uuid        NOT NULL REFERENCES trainer (id),
  booking_id uuid        UNIQUE REFERENCES booking (id) ON DELETE CASCADE,
  member_id  uuid        NOT NULL REFERENCES member (id),
  starts_at  timestamptz NOT NULL,
  ends_at    timestamptz NOT NULL,
  status     varchar(12) NOT NULL DEFAULT 'BOOKED'
                CHECK (status IN ('BOOKED', 'CONFIRMED', 'CANCELLED', 'COMPLETED')),
  CONSTRAINT trainer_session_period CHECK (ends_at > starts_at)
);
-- Database-level double-booking prevention for trainer sessions.
ALTER TABLE trainer_session
  ADD CONSTRAINT trainer_session_no_overlap
  EXCLUDE USING gist (trainer_id WITH =, tstzrange(starts_at, ends_at) WITH &&)
  WHERE (status IN ('BOOKED', 'CONFIRMED'));

CREATE TABLE class_enrollment (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  class_id   uuid        NOT NULL REFERENCES fitness_class (id) ON DELETE CASCADE,
  member_id  uuid        NOT NULL REFERENCES member (id),
  booking_id uuid        NOT NULL UNIQUE REFERENCES booking (id) ON DELETE CASCADE,
  status     varchar(12) NOT NULL DEFAULT 'ENROLLED'
                CHECK (status IN ('ENROLLED', 'ATTENDED', 'NO_SHOW', 'CANCELLED')),
  marked_at  timestamptz,
  marked_by  uuid REFERENCES app_user (id),
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (class_id, member_id)
);
CREATE INDEX enrollment_class ON class_enrollment (class_id, status);

CREATE TABLE waitlist_entry (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  class_id   uuid        NOT NULL REFERENCES fitness_class (id) ON DELETE CASCADE,
  member_id  uuid        NOT NULL REFERENCES member (id),
  position   integer,
  original_position integer NOT NULL,
  status     varchar(12) NOT NULL DEFAULT 'WAITING'
                CHECK (status IN ('WAITING', 'PROMOTED', 'LEFT', 'SKIPPED', 'EXPIRED')),
  promoted_booking_id uuid REFERENCES booking (id),
  created_at timestamptz NOT NULL DEFAULT now(),
  resolved_at timestamptz,
  CONSTRAINT waitlist_position CHECK (status <> 'WAITING' OR position IS NOT NULL),
  UNIQUE (class_id, member_id),
  -- Deferrable so a leave can compact the queue inside one transaction.
  CONSTRAINT waitlist_position_unique UNIQUE (class_id, position) DEFERRABLE INITIALLY DEFERRED
);
CREATE INDEX waitlist_queue ON waitlist_entry (class_id, status, position);

CREATE TABLE pricing_rule (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name        varchar(80) NOT NULL,
  kind        varchar(10) NOT NULL CHECK (kind IN ('PEAK', 'OFFPEAK', 'WEEKEND')),
  days_of_week smallint[] NOT NULL,
  start_time  time,
  end_time    time,
  multiplier  numeric(4, 2) NOT NULL CHECK (multiplier > 0),
  priority    integer      NOT NULL DEFAULT 0,
  active      boolean      NOT NULL DEFAULT true,
  updated_at  timestamptz  NOT NULL DEFAULT now(),
  CONSTRAINT pricing_rule_time CHECK (
    (start_time IS NULL AND end_time IS NULL) OR
    (start_time IS NOT NULL AND end_time IS NOT NULL AND end_time > start_time))
);

-- --------------------------------------------------------------- payments ----
CREATE TABLE payment (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  booking_id      uuid         REFERENCES booking (id),
  subscription_id uuid         REFERENCES subscription (id),
  member_id       uuid         NOT NULL REFERENCES member (id),
  purpose         varchar(16)  NOT NULL DEFAULT 'BOOKING' CHECK (purpose IN ('BOOKING', 'MEMBERSHIP')),
  gateway         varchar(16)  NOT NULL CHECK (gateway IN ('RAZORPAY', 'FAKE')),
  order_id        varchar(80)  NOT NULL,
  gateway_payment_id varchar(80),
  status          varchar(16)  NOT NULL
                    CHECK (status IN ('CREATED', 'AUTHORIZED', 'CAPTURED', 'FAILED', 'REFUNDED')),
  amount          numeric(10, 2) NOT NULL CHECK (amount >= 0),
  currency        varchar(3)      NOT NULL DEFAULT 'INR',
  idempotency_key varchar(100),
  signature       varchar(255),
  raw             jsonb,
  failure_reason  varchar(255),
  created_at      timestamptz  NOT NULL DEFAULT now(),
  captured_at     timestamptz,
  version         bigint       NOT NULL DEFAULT 0,
  UNIQUE (gateway, order_id),
  CONSTRAINT payment_target CHECK (
    (purpose = 'BOOKING' AND booking_id IS NOT NULL) OR
    (purpose = 'MEMBERSHIP' AND subscription_id IS NOT NULL))
);
CREATE UNIQUE INDEX payment_idempotency ON payment (member_id, idempotency_key)
  WHERE idempotency_key IS NOT NULL;
CREATE INDEX payment_booking ON payment (booking_id);
CREATE INDEX payment_status ON payment (status) WHERE status IN ('CREATED', 'AUTHORIZED');

CREATE TABLE refund (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  payment_id       uuid         NOT NULL REFERENCES payment (id),
  booking_id       uuid         NOT NULL REFERENCES booking (id),
  amount           numeric(10, 2) NOT NULL CHECK (amount >= 0),
  reason           varchar(200) NOT NULL,
  status           varchar(12)  NOT NULL CHECK (status IN ('PENDING', 'PROCESSED', 'FAILED')),
  gateway_refund_id varchar(80),
  created_at       timestamptz  NOT NULL DEFAULT now(),
  processed_at     timestamptz
);
CREATE INDEX refund_booking ON refund (booking_id);

CREATE TABLE saved_payment_method (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  member_id  uuid        NOT NULL UNIQUE REFERENCES member (id) ON DELETE CASCADE,
  gateway    varchar(16) NOT NULL CHECK (gateway IN ('RAZORPAY', 'FAKE')),
  token      varchar(120) NOT NULL,
  brand      varchar(24) NOT NULL,
  last4      varchar(4)     NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE webhook_event (
  id           bigserial PRIMARY KEY,
  gateway      varchar(16) NOT NULL,
  event_id     varchar(120) NOT NULL,
  payload      jsonb       NOT NULL,
  signature    varchar(512),
  received_at  timestamptz NOT NULL DEFAULT now(),
  processed_at timestamptz,
  UNIQUE (gateway, event_id)
);

-- ------------------------------------------------- shared infrastructure -----
CREATE TABLE notification (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  channel    varchar(10) NOT NULL CHECK (channel IN ('IN_APP', 'EMAIL', 'PUSH')),
  template   varchar(48) NOT NULL,
  subject    varchar(200) NOT NULL,
  body       text        NOT NULL,
  status     varchar(12) NOT NULL DEFAULT 'PENDING'
                CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'SKIPPED')),
  payload    jsonb,
  dedupe_key varchar(160),
  created_at timestamptz NOT NULL DEFAULT now(),
  read_at    timestamptz
);
CREATE UNIQUE INDEX notification_dedupe ON notification (dedupe_key)
  WHERE dedupe_key IS NOT NULL;
CREATE INDEX notification_user ON notification (user_id, created_at DESC);
CREATE INDEX notification_unread ON notification (user_id) WHERE read_at IS NULL;

CREATE TABLE audit_log (
  id          bigserial PRIMARY KEY,
  actor_id    uuid,
  actor_email varchar(255),
  action      varchar(64) NOT NULL,
  entity_type varchar(40) NOT NULL,
  entity_id   varchar(64),
  details     jsonb,
  trace_id    varchar(64),
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX audit_log_created ON audit_log (created_at DESC);

CREATE TABLE outbox_event (
  id             uuid PRIMARY KEY,
  event_type     varchar(64) NOT NULL,
  aggregate_type varchar(32) NOT NULL,
  aggregate_id   uuid        NOT NULL,
  payload        jsonb       NOT NULL,
  occurred_at    timestamptz NOT NULL,
  created_at     timestamptz NOT NULL DEFAULT now(),
  published_at   timestamptz,
  attempts       integer     NOT NULL DEFAULT 0,
  next_attempt_at timestamptz NOT NULL DEFAULT now(),
  last_error     text
);
CREATE INDEX outbox_pending ON outbox_event (next_attempt_at, created_at) WHERE published_at IS NULL;

CREATE TABLE outbox_dead_letter (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  event_id   uuid        NOT NULL,
  event_type varchar(64) NOT NULL,
  payload    jsonb       NOT NULL,
  attempts   integer     NOT NULL,
  last_error text,
  failed_at  timestamptz NOT NULL DEFAULT now(),
  replayed   boolean     NOT NULL DEFAULT false
);
CREATE INDEX dead_letter_unreplayed ON outbox_dead_letter (failed_at) WHERE replayed = false;

CREATE TABLE processed_event (
  event_id     uuid        NOT NULL,
  consumer     varchar(64) NOT NULL,
  processed_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (event_id, consumer)
);
