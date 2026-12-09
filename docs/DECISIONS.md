# Design decisions

## Architecture

- Four bounded contexts: facility, booking, membership, payments. `identity`, `shared`,
  `notification`, `audit`, `realtime` and `admin` are platform modules.
- A context exposes data only through its `api` package. `ArchitectureTest` fails the build when a
  context reaches into another context's `app`, `domain`, `infra` or `web` packages.
- Domain packages hold no Spring or JPA code. JPA entities live in `*.infra`.
- `TierCode` sits in `com.slotsnap.shared.domain` so contexts never import each other's domain.

## Booking

- The booking lifecycle is a state pattern (`BookingState`, sealed). Every transition is covered by
  an exhaustive 49-pair table test.
- Holds last 10 minutes (`app.booking.payment-hold-minutes`). Promotion holds last 15 minutes.
- Prices are snapshotted onto the booking as JSON. Later rule or tier edits never change a booked
  price.
- Cancellation refund policy: 100% at 24h+, 50% from 2h to 24h, 0% below 2h. The quote is shown
  before cancelling.
- Court overlap is prevented by PostgreSQL exclusion constraints (`btree_gist`), not only by
  application checks.

## Capacity and concurrency

- A seat is claimed with `UPDATE fitness_class SET seats_taken = seats_taken + 1
  WHERE seats_taken < capacity`. A database `CHECK (seats_taken <= capacity)` is the last defence.
- Waitlist positions are assigned under a per-class advisory lock inside the same transaction.
- The outbox relay leases rows with `FOR UPDATE SKIP LOCKED`, so several relays can run at once.

## Payments

- `PaymentGateway` has two implementations: `FakeGateway` (deterministic, offline) and
  `RazorpayGateway` (test mode, HMAC signatures, webhooks).
- The gateway is selected at startup from the presence of Razorpay credentials.
- Booking confirmation happens only after signature verification. Webhooks are verified against the
  raw body and deduplicated by event id.
- Refunds are recorded once per booking. A partial refund keeps the payment `CAPTURED`.
- Receipts are generated with OpenPDF and show the frozen price breakdown, CGST and SGST.
- With Razorpay (real card flows), membership dues need a saved payment method for server-side
  charging, because Razorpay requires customer authentication for a new card. Without a saved
  method the purchase returns `422 PAYMENT_METHOD_REQUIRED`. The Fake gateway charges directly, so
  the offline demo never hits this.

## Data and operations

- Flyway migrations are the only schema source; Hibernate runs in `validate` mode.
- The project uses a private PostgreSQL 16 cluster on port **5540** to avoid touching any installed
  PostgreSQL service. Port 55434 was unusable on this machine because Windows reserved it for
  Hyper-V after a restart.
- Audit entries are written by an outbox consumer, so they cannot be lost when an API call succeeds
  but the audit insert would fail.
