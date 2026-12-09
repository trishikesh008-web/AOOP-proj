import { apiDownload, apiFetch } from './http';
import type {
  AdminDashboard,
  AuditEntry,
  Booking,
  CancellationQuote,
  ClassSession,
  CourtDay,
  CreditLedger,
  Inbox,
  JoinResult,
  MembershipSnapshot,
  OutboxView,
  Page,
  Payment,
  PricingRule,
  PricingRuleInput,
  Profile,
  SavedPaymentMethod,
  Subscription,
  TierInfo,
  Trainer,
  Facility,
  WaitlistStatus,
} from './types';

export interface ClassFilters {
  from?: string;
  to?: string;
  sport?: string;
  facilityId?: string;
  availableOnly?: boolean;
}

/** One function per API route, typed with the normalised shapes. */
export const api = {
  auth: {
    login: (email: string, password: string) =>
      apiFetch<Record<string, unknown>>('/api/auth/login', {
        method: 'POST',
        body: { email, password },
        anonymous: true,
      }),
    register: (input: { email: string; password: string; fullName: string; phone?: string }) =>
      apiFetch<Record<string, unknown>>('/api/auth/register', {
        method: 'POST',
        body: { ...input, timezone: 'Asia/Kolkata' },
        anonymous: true,
      }),
    logout: () => apiFetch<void>('/api/auth/logout', { method: 'POST' }),
    resendVerification: () =>
      apiFetch<{ status: string; token?: string }>('/api/auth/resend-verification', {
        method: 'POST',
      }),
  },

  catalogue: {
    facilities: (params: { sport?: string; q?: string } = {}) => {
      const query = new URLSearchParams();
      if (params.sport) query.set('sport', params.sport);
      if (params.q) query.set('q', params.q);
      const suffix = query.toString();
      return apiFetch<Facility[]>(`/api/facilities${suffix ? `?${suffix}` : ''}`);
    },
    sports: () => apiFetch<string[]>('/api/sports'),
    trainers: (sport?: string) =>
      apiFetch<Trainer[]>(`/api/trainers${sport ? `?sport=${sport}` : ''}`),
    classes: (filters: ClassFilters) => {
      const query = new URLSearchParams();
      if (filters.from) query.set('from', filters.from);
      if (filters.to) query.set('to', filters.to);
      if (filters.sport) query.set('sport', filters.sport);
      if (filters.facilityId) query.set('facilityId', filters.facilityId);
      if (filters.availableOnly) query.set('availableOnly', 'true');
      return apiFetch<ClassSession[]>(`/api/classes?${query.toString()}`);
    },
  },

  courts: {
    day: (courtId: string, date: string) =>
      apiFetch<CourtDay>(`/api/courts/${courtId}/availability?date=${date}`),
    pricePreview: (courtId: string, start: string, end: string) =>
      apiFetch<unknown>(
        `/api/pricing/preview?courtId=${courtId}&start=${encodeURIComponent(start)}&end=${encodeURIComponent(end)}`,
      ),
  },

  bookings: {
    createCourt: (courtId: string, start: string, end: string, idempotencyKey: string) =>
      apiFetch<Booking>('/api/bookings', {
        method: 'POST',
        body: { courtId, start, end },
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
    createTrainerSession: (trainerId: string, start: string, idempotencyKey: string) =>
      apiFetch<Booking>('/api/bookings/pt', {
        method: 'POST',
        body: { trainerId, start },
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
    list: (params: { status?: string; page?: number; size?: number } = {}) => {
      const query = new URLSearchParams();
      if (params.status) query.set('status', params.status);
      query.set('page', String(params.page ?? 0));
      query.set('size', String(params.size ?? 20));
      return apiFetch<Page<Booking>>(`/api/bookings?${query.toString()}`);
    },
    get: (id: string) => apiFetch<Booking>(`/api/bookings/${id}`),
    cancellationQuote: (id: string) =>
      apiFetch<CancellationQuote>(`/api/bookings/${id}/cancellation-quote`),
    cancel: (id: string, reason: string) =>
      apiFetch<Booking>(`/api/bookings/${id}/cancel`, {
        method: 'POST',
        body: { reason },
        headers: { 'Idempotency-Key': `cancel-${id}` },
      }),
    rescheduleClass: (id: string, classId: string) =>
      apiFetch<Booking>(`/api/bookings/${id}/reschedule`, {
        method: 'POST',
        body: { classId },
      }),
  },

  classes: {
    join: (classId: string) =>
      apiFetch<JoinResult>(`/api/classes/${classId}/join`, { method: 'POST' }),
    waitlistStatus: (classId: string) =>
      apiFetch<WaitlistStatus>(`/api/classes/${classId}/waitlist/me`),
    leaveWaitlist: (classId: string) =>
      apiFetch<void>(`/api/classes/${classId}/waitlist`, { method: 'DELETE' }),
    myWaitlists: () => apiFetch<WaitlistStatus[]>('/api/waitlist'),
  },

  payments: {
    initiate: (bookingId: string) =>
      apiFetch<Payment>(`/api/bookings/${bookingId}/payments`, {
        method: 'POST',
        headers: { 'Idempotency-Key': `pay-${bookingId}` },
      }),
    confirm: (paymentId: string, gatewayPaymentId: string, signature: string) =>
      apiFetch<Payment>(`/api/payments/${paymentId}/confirm`, {
        method: 'POST',
        body: { gatewayPaymentId, signature },
      }),
    forBooking: (bookingId: string) =>
      apiFetch<{ payments: Payment[]; refunds: Payment[] }>(`/api/bookings/${bookingId}/payments`),
    receipt: (bookingId: string, reference: string) =>
      apiDownload(`/api/bookings/${bookingId}/receipt.pdf`, `${reference || 'slotsnap'}-receipt.pdf`),
    savedMethods: () => apiFetch<SavedPaymentMethod[]>('/api/me/payment-methods'),
    saveMethod: (input: { token: string; brand: string; last4: string }) =>
      apiFetch<void>('/api/me/payment-methods', { method: 'POST', body: input }),
    removeMethod: () => apiFetch<void>('/api/me/payment-methods', { method: 'DELETE' }),
  },

  membership: {
    current: () => apiFetch<MembershipSnapshot>('/api/membership'),
    tiers: () => apiFetch<TierInfo[]>('/api/membership/tiers'),
    subscribe: (tier: string) =>
      apiFetch<Subscription>('/api/membership/subscribe', {
        method: 'POST',
        body: { tier },
        headers: { 'Idempotency-Key': `subscribe-${tier}-${Date.now()}` },
      }),
    cancel: () => apiFetch<Subscription>('/api/membership/cancel', { method: 'POST' }),
    credits: () => apiFetch<CreditLedger>('/api/membership/credits'),
  },

  notifications: {
    inbox: () => apiFetch<Inbox>('/api/notifications?limit=50'),
    markRead: (id: string) =>
      apiFetch<void>(`/api/notifications/${id}/read`, { method: 'POST' }),
    markAllRead: () => apiFetch<void>('/api/notifications/read-all', { method: 'POST' }),
    savePushToken: (token: string) =>
      apiFetch<void>('/api/me/push-token', { method: 'PUT', body: { token } }),
  },

  me: {
    profile: () => apiFetch<Profile>('/api/me'),
    updatePhone: (phone: string) =>
      apiFetch<Profile>('/api/me/profile', { method: 'PUT', body: { phone } }),
    updatePreferences: (emailOptIn: boolean, pushOptIn: boolean) =>
      apiFetch<{ emailOptIn: boolean; pushOptIn: boolean }>('/api/me/preferences', {
        method: 'PUT',
        body: { emailOptIn, pushOptIn },
      }),
  },

  admin: {
    dashboard: () => apiFetch<AdminDashboard>('/api/admin/dashboard'),
    bookings: (params: { status?: string; page?: number; size?: number } = {}) => {
      const query = new URLSearchParams();
      if (params.status) query.set('status', params.status);
      query.set('page', String(params.page ?? 0));
      query.set('size', String(params.size ?? 25));
      return apiFetch<Page<Booking>>(`/api/admin/bookings?${query.toString()}`);
    },
    cancelBooking: (id: string, reason: string) =>
      apiFetch<{ id: string; status: string }>(`/api/admin/bookings/${id}/cancel`, {
        method: 'POST',
        body: { reason },
      }),
    tiers: () => apiFetch<TierInfo[]>('/api/admin/tiers'),
    updateTier: (
      code: string,
      input: {
        bookingWindowDays: number;
        discountPercent: number;
        monthlyCredits: number;
        maxActiveBookings: number;
        allowsPersonalTraining: boolean;
        monthlyPrice: number;
      },
    ) => apiFetch<TierInfo>(`/api/admin/tiers/${code}`, { method: 'PUT', body: input }),
    pricingRules: () => apiFetch<PricingRule[]>('/api/admin/pricing-rules'),
    pricingKinds: () => apiFetch<string[]>('/api/admin/pricing-rules/kinds'),
    createPricingRule: (input: PricingRuleInput) =>
      apiFetch<PricingRule>('/api/admin/pricing-rules', { method: 'POST', body: input }),
    updatePricingRule: (id: string, input: PricingRuleInput) =>
      apiFetch<PricingRule>(`/api/admin/pricing-rules/${id}`, { method: 'PUT', body: input }),
    deletePricingRule: (id: string) =>
      apiFetch<void>(`/api/admin/pricing-rules/${id}`, { method: 'DELETE' }),
    audit: (limit = 100) => apiFetch<AuditEntry[]>(`/api/admin/audit?limit=${limit}`),
    outbox: () => apiFetch<OutboxView>('/api/admin/outbox'),
    retryDeadLetter: (id: string) =>
      apiFetch<void>(`/api/admin/outbox/dead-letters/${id}/retry`, { method: 'POST' }),
    exportBookings: () => apiDownload('/api/admin/export/bookings.csv', 'bookings.csv'),
  },
};
