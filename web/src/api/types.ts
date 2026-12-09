/** Types for the SlotSnap API. The transport layer unwraps typed ids and money objects. */

export type Role = 'MEMBER' | 'TRAINER' | 'ADMIN';

/** Money as the client sees it: a plain number of rupees plus its currency. */
export interface Money {
  amount: number;
  currency: string;
}

export interface Session {
  accessToken: string;
  refreshToken: string;
  userId: string;
  memberId: string | null;
  email: string;
  fullName: string;
  role: Role;
  emailVerified: boolean;
  verificationToken?: string;
  /** Epoch milliseconds at which the access token stops working. */
  expiresAt: number;
}

export interface Court {
  id: string;
  facilityId: string;
  name: string;
  sport: string;
  basePrice: Money;
  active: boolean;
  facilityName: string;
  zone: string;
  opensAt: string;
  closesAt: string;
}

export interface Facility {
  id: string;
  name: string;
  address: string;
  city: string;
  timezone: string;
  opensAt: string;
  closesAt: string;
  courts: Court[];
}

export interface Trainer {
  id: string;
  displayName: string;
  bio?: string;
  sport: string;
  hourlyRate: Money;
  active: boolean;
}

export interface ClassSession {
  id: string;
  facilityId: string;
  courtId: string;
  trainerId: string;
  trainerName: string;
  title: string;
  sport: string;
  startsAt: string;
  endsAt: string;
  capacity: number;
  seatsTaken: number;
  basePrice: Money;
  status: string;
  facilityName: string;
  zone: string;
}

export interface PriceBreakdown {
  baseAmount: Money;
  strategy: string;
  ruleName: string;
  multiplier: number;
  afterMultiplier: Money;
  tier: string;
  discountPercent: number;
  discountAmount: Money;
  creditApplied: boolean;
  finalAmount: Money;
  currency: string;
  explanation: string;
}

export type SlotStatus = 'FREE' | 'BOOKED' | 'MAINTENANCE' | 'PAST';

export interface SlotOption {
  slot: { courtId: string; start: string; end: string };
  status: SlotStatus;
  price: PriceBreakdown | null;
}

export interface CourtDay {
  courtId: string;
  courtName: string;
  timezone: string;
  date: string;
  opensAt: string;
  closesAt: string;
  slots: SlotOption[];
}

export type BookingStatus =
  | 'REQUESTED'
  | 'PENDING_PAYMENT'
  | 'CONFIRMED'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'EXPIRED'
  | 'WAITLISTED';

export interface Booking {
  id: string;
  reference: string;
  kind: string;
  status: BookingStatus;
  start: string;
  end: string;
  title: string;
  facility: string;
  trainer?: string;
  amount: Money;
  creditApplied: boolean;
  priceBreakdown?: PriceBreakdown;
  holdExpiresAt?: string;
  createdAt: string;
  cancelledAt?: string;
  refundAmount?: Money;
}

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
}

export interface Payment {
  id: string;
  gateway: string;
  orderId: string;
  status: string;
  amount: Money;
  purpose: string;
  createdAt?: string;
  mockPaymentId?: string;
  testSignature?: string;
}

export interface WaitlistStatus {
  classId: string;
  classTitle: string;
  state: string;
  position: number;
  totalWaiting: number;
  seatsAvailable: number;
  holdExpiresAt?: string;
  bookingId?: string;
  startsAt: string;
}

export interface JoinResult {
  booking?: Booking;
  waitlisted: boolean;
  position?: number;
  message: string;
  confirmed: boolean;
  classInfo: ClassSession;
}

export interface SavedPaymentMethod {
  brand: string;
  last4: string;
  gateway: string;
}

export interface Entitlement {
  memberId: string;
  active: boolean;
  tier: string;
  bookingWindowDays: number;
  discountPercent: number;
  monthlyCredits: number;
  maxActiveBookings: number;
  allowsPersonalTraining: boolean;
  creditBalance: number;
  expiresAt?: string;
}

export interface TierInfo {
  code: string;
  displayName: string;
  perkSummary: string;
  bookingWindowDays: number;
  discountPercent: number;
  monthlyCredits: number;
  maxActiveBookings: number;
  allowsPersonalTraining: boolean;
  monthlyPrice: Money;
}

export interface Subscription {
  id: string;
  tier: string;
  status: string;
  startedAt: string;
  expiresAt: string;
  pricePaid: Money;
  daysRemaining: number;
}

export interface MembershipSnapshot {
  entitlement: Entitlement;
  subscription: Subscription | Record<string, never>;
  history: Subscription[];
}

export interface CreditEntry {
  id: string;
  delta: number;
  reason: string;
  balanceAfter: number;
  createdAt: string;
  period: string;
}

export interface CreditLedger {
  balance: number;
  entries: CreditEntry[];
}

export interface NotificationItem {
  id: string;
  template: string;
  subject: string;
  body: string;
  createdAt: string;
  readAt?: string;
  payload?: Record<string, unknown>;
}

export interface Inbox {
  unread: number;
  items: NotificationItem[];
}

export interface Profile {
  id: string;
  userId: string;
  fullName: string;
  email: string;
  phone?: string;
  timezone: string;
  emailOptIn: boolean;
  pushOptIn: boolean;
  emailVerified: boolean;
  membership: Entitlement;
}

export interface CancellationQuote {
  refundAmount: Money;
  percent: number;
  explanation: string;
  cancellable: boolean;
}

export interface AdminKpis {
  bookingsToday: number;
  revenueToday: number;
  activeMembers: number;
  waitlistedNow: number;
  cancellationRate: number;
  utilisation: number;
  outboxPending: number;
}

export interface RevenuePoint {
  day: string;
  revenue: number;
  payments: number;
}

export interface UtilisationRow {
  facility: string;
  court: string;
  bookedMinutes: number;
  utilisationPercent: number;
}

export interface PeakHourCell {
  dayOfWeek: number;
  hour: number;
  bookings: number;
}

export interface WaitlistStats {
  total: number;
  promoted: number;
  skipped: number;
  fillRatePercent: number;
}

export interface CancellationStats {
  cancelled: number;
  total: number;
  ratePercent: number;
}

export interface AdminDashboard {
  kpis: AdminKpis;
  revenue: RevenuePoint[];
  utilisation: UtilisationRow[];
  peakHours: PeakHourCell[];
  waitlist: WaitlistStats;
  cancellations: CancellationStats;
}

export interface PricingRule {
  id: string;
  name: string;
  kind: string;
  daysOfWeek: number[];
  startTime?: string;
  endTime?: string;
  multiplier: number;
  priority: number;
  active: boolean;
}

export interface PricingRuleInput {
  name: string;
  kind: string;
  daysOfWeek: number[];
  startTime: string | null;
  endTime: string | null;
  multiplier: number;
  priority: number;
  active: boolean;
}

export interface AuditEntry {
  id: number;
  actorId?: string;
  actorEmail?: string;
  action: string;
  entityType: string;
  entityId: string;
  details: string;
  createdAt: string;
}

export interface OutboxEvent {
  id: string;
  eventType: string;
  aggregateType?: string;
  aggregateId?: string;
  attempts: number;
  nextAttemptAt?: string;
  createdAt?: string;
}

export interface DeadLetter {
  id: string;
  eventId: string;
  eventType: string;
  attempts: number;
  lastError: string;
  failedAt: string;
  replayed: boolean;
}

export interface OutboxView {
  summary: { pending: number; deadLetters: number; publishedLastHour: number };
  pending: OutboxEvent[];
  deadLetters: DeadLetter[];
}
