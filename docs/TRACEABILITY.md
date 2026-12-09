# Requirement traceability

State legend: **done** (implemented and exercised), **partial**, **open** (not built yet).

| Area | Requirement | State | Evidence |
| --- | --- | --- | --- |
| Stack | Java 21, Spring Boot 3, Security JWT, JPA/JDBC, Flyway, PostgreSQL 16, springdoc | done | `backend/pom.xml`, `application.yml`, running API |
| Money | INR `Money` value object, paise rounding | done | `MoneyTest` |
| Slots | `Slot` value object, 30/60 grid, overlap, hours, maintenance | done | `SlotTest` |
| Capacity | Domain invariant + atomic SQL + DB CHECK | done | `FacilityCatalogService.claim`, `V1` CHECK |
| Membership | Sealed `MembershipTier`, three tiers, exhaustive switches | done | `MembershipTier`, `TierCatalogService` |
| Contracts | `Contracts.require/ensure/invariant`, typed exceptions | done | `ContractsTest` |
| Booking states | State pattern, full transition table | done | `BookingStateTest` (49 pairs) |
| Holds | 10-minute payment hold, expiry job | done | `BookingService`, `AppProperties` |
| Refunds | 100/50/0 policy with quote | done | `RefundPolicyTest`, `/cancellation-quote` |
| Pricing | Strategies, admin rules, tier discount, credit, snapshot | done | `PriceCalculatorTest` (jqwik properties) |
| Waitlist | FIFO positions, promotion, 15-minute hold | done (promotion UI pending) | `ClassJoinConcurrencyIT`: 100 joins give one enrolment and positions 1..99 |
| Outbox | Transactional outbox, SKIP LOCKED, backoff, dead letters | done | `OutboxRelayIT`: rollback, crash-before-publish, duplicate delivery, two relays |
| Payments | Gateway abstraction, signature check, refunds, PDF receipt | done | `scripts/smoke-test.sh` (booking → pay → confirm → PDF) |
| Payments | Webhook idempotency and reconciliation | done (reconciliation job untested) | `RazorpayWebhookIT`: replay, second event id, bad signature |
| Notifications | In-app, SMTP, Expo push, preferences, templates | partial | Implemented; email/push not exercised locally (no MailHog/device) |
| Admin | Dashboard KPIs, CSV, audit, tier edit, outbox monitor | done | `web/src/pages/admin/*`; checked by hand in the browser |
| Security | JWT rotation, lockout, rate limit, CORS | done | Login exercised in smoke test |
| Tests | Unit suite | done | `mvn test` green |
| Tests | Integration, concurrency (100 joins), ArchUnit | done | `mvn verify`: 54 unit + 8 integration tests green against PostgreSQL 16 |
| Web | React + TS + Vite + Tailwind + React Query | done | `web/`; `npm run build` green, pages checked by hand |
| Mobile | Expo app | open | not built |
| Docs | README, decisions, traceability | done | this file set |
| Docs | C4, ER, sequence diagrams, Postman, demo script | open | not written |
| Ops | Dockerfiles, Compose, CI, Makefile | open | not built |
| Demo | Seeded data and accounts | done | 2 facilities, 6 courts, 32 classes, 33 members |
