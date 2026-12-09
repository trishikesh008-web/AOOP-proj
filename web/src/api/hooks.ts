import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query';
import { api, type ClassFilters } from './client';
import type { Booking, PricingRuleInput } from './types';

/** Query keys in one place so realtime events and mutations invalidate the right data. */
export const keys = {
  facilities: (sport: string, q: string) => ['facilities', sport, q] as const,
  facilitiesAll: ['facilities'] as const,
  sports: ['sports'] as const,
  trainers: (sport: string) => ['trainers', sport] as const,
  classes: (filters: ClassFilters) => ['classes', filters] as const,
  classPrefix: ['classes'] as const,
  courtDay: (courtId: string, date: string) => ['court-day', courtId, date] as const,
  courtDayPrefix: ['court-day'] as const,
  bookings: (status: string) => ['bookings', status] as const,
  bookingsAll: ['bookings'] as const,
  booking: (id: string) => ['booking', id] as const,
  waitlists: ['waitlists'] as const,
  membership: ['membership'] as const,
  tiers: ['tiers'] as const,
  credits: ['credits'] as const,
  inbox: ['inbox'] as const,
  profile: ['profile'] as const,
  savedMethods: ['saved-methods'] as const,
  adminDashboard: ['admin', 'dashboard'] as const,
  adminBookings: (status: string, page: number) => ['admin', 'bookings', status, page] as const,
  adminBookingsAll: ['admin', 'bookings'] as const,
  adminTiers: ['admin', 'tiers'] as const,
  adminPricing: ['admin', 'pricing'] as const,
  adminAudit: ['admin', 'audit'] as const,
  adminOutbox: ['admin', 'outbox'] as const,
};

/** Invalidates everything a booking change can affect: availability, lists, membership credits. */
export function invalidateBookingData(client: QueryClient): void {
  void client.invalidateQueries({ queryKey: keys.courtDayPrefix });
  void client.invalidateQueries({ queryKey: keys.bookingsAll });
  void client.invalidateQueries({ queryKey: keys.waitlists });
  void client.invalidateQueries({ queryKey: keys.membership });
  void client.invalidateQueries({ queryKey: keys.credits });
  void client.invalidateQueries({ queryKey: keys.classPrefix });
  void client.invalidateQueries({ queryKey: keys.adminDashboard });
}

export function useFacilities(sport: string, q: string, enabled = true) {
  return useQuery({
    queryKey: keys.facilities(sport, q),
    queryFn: () => api.catalogue.facilities({ sport: sport || undefined, q: q || undefined }),
    enabled,
  });
}

export function useSports() {
  return useQuery({
    queryKey: keys.sports,
    queryFn: api.catalogue.sports,
    staleTime: Infinity,
  });
}

export function useTrainers(sport = '') {
  return useQuery({
    queryKey: keys.trainers(sport),
    queryFn: () => api.catalogue.trainers(sport || undefined),
  });
}

export function useClasses(filters: ClassFilters) {
  return useQuery({
    queryKey: keys.classes(filters),
    queryFn: () => api.catalogue.classes(filters),
    // Availability changes while people book, so the class list refreshes on its own.
    refetchInterval: 30_000,
  });
}

export function useCourtDay(courtId: string | undefined, date: string) {
  return useQuery({
    queryKey: keys.courtDay(courtId ?? '', date),
    queryFn: () => api.courts.day(courtId as string, date),
    enabled: Boolean(courtId),
    refetchInterval: 20_000,
  });
}

export function useBookings(status = '') {
  return useQuery({
    queryKey: keys.bookings(status),
    queryFn: () => api.bookings.list({ status: status || undefined, size: 50 }),
    refetchInterval: 30_000,
  });
}

export function useBooking(id: string | undefined) {
  return useQuery({
    queryKey: keys.booking(id ?? ''),
    queryFn: () => api.bookings.get(id as string),
    enabled: Boolean(id),
  });
}

export function useWaitlists(enabled: boolean) {
  return useQuery({
    queryKey: keys.waitlists,
    queryFn: api.classes.myWaitlists,
    enabled,
    refetchInterval: 20_000,
  });
}

export function useMembership(enabled: boolean) {
  return useQuery({
    queryKey: keys.membership,
    queryFn: api.membership.current,
    enabled,
  });
}

export function useTiers() {
  return useQuery({ queryKey: keys.tiers, queryFn: api.membership.tiers, staleTime: 60_000 });
}

export function useCredits(enabled: boolean) {
  return useQuery({
    queryKey: keys.credits,
    queryFn: api.membership.credits,
    enabled,
  });
}

export function useInbox(enabled: boolean) {
  return useQuery({
    queryKey: keys.inbox,
    queryFn: api.notifications.inbox,
    enabled,
    refetchInterval: 60_000,
  });
}

export function useProfile(enabled: boolean) {
  return useQuery({ queryKey: keys.profile, queryFn: api.me.profile, enabled });
}

export function useSavedMethods(enabled: boolean) {
  return useQuery({
    queryKey: keys.savedMethods,
    queryFn: api.payments.savedMethods,
    enabled,
  });
}

export function useAdminDashboard(enabled: boolean) {
  return useQuery({
    queryKey: keys.adminDashboard,
    queryFn: api.admin.dashboard,
    enabled,
    refetchInterval: 60_000,
  });
}

export function useAdminBookings(status: string, page: number) {
  return useQuery({
    queryKey: keys.adminBookings(status, page),
    queryFn: () => api.admin.bookings({ status: status || undefined, page }),
  });
}

export function useAdminTiers() {
  return useQuery({ queryKey: keys.adminTiers, queryFn: api.admin.tiers });
}

export function useAdminPricing() {
  return useQuery({ queryKey: keys.adminPricing, queryFn: api.admin.pricingRules });
}

export function useAdminAudit() {
  return useQuery({ queryKey: keys.adminAudit, queryFn: () => api.admin.audit(100) });
}

export function useAdminOutbox() {
  return useQuery({
    queryKey: keys.adminOutbox,
    queryFn: api.admin.outbox,
    refetchInterval: 30_000,
  });
}

/** Booking mutations shared by the court, class and booking screens. */
export function useBookingMutations() {
  const client = useQueryClient();

  const bookCourt = useMutation({
    mutationFn: (input: { courtId: string; start: string; end: string }) =>
      api.bookings.createCourt(input.courtId, input.start, input.end, crypto.randomUUID()),
    onSuccess: () => invalidateBookingData(client),
  });

  const bookTrainer = useMutation({
    mutationFn: (input: { trainerId: string; start: string }) =>
      api.bookings.createTrainerSession(input.trainerId, input.start, crypto.randomUUID()),
    onSuccess: () => invalidateBookingData(client),
  });

  const joinClass = useMutation({
    mutationFn: (classId: string) => api.classes.join(classId),
    onSuccess: () => invalidateBookingData(client),
  });

  const leaveWaitlist = useMutation({
    mutationFn: (classId: string) => api.classes.leaveWaitlist(classId),
    onSuccess: () => invalidateBookingData(client),
  });

  const cancelBooking = useMutation({
    mutationFn: (input: { id: string; reason: string }) =>
      api.bookings.cancel(input.id, input.reason),
    onSuccess: (booking: Booking) => {
      invalidateBookingData(client);
      void client.invalidateQueries({ queryKey: keys.booking(booking.id) });
    },
  });

  const confirmPayment = useMutation({
    mutationFn: (input: { paymentId: string; gatewayPaymentId: string; signature: string }) =>
      api.payments.confirm(input.paymentId, input.gatewayPaymentId, input.signature),
    onSuccess: () => invalidateBookingData(client),
  });

  return { bookCourt, bookTrainer, joinClass, leaveWaitlist, cancelBooking, confirmPayment };
}

export function useMembershipMutations() {
  const client = useQueryClient();
  const subscribe = useMutation({
    mutationFn: (tier: string) => api.membership.subscribe(tier),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: keys.membership });
      void client.invalidateQueries({ queryKey: keys.tiers });
      void client.invalidateQueries({ queryKey: keys.profile });
      void client.invalidateQueries({ queryKey: keys.credits });
    },
  });
  const cancel = useMutation({
    mutationFn: api.membership.cancel,
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: keys.membership });
      void client.invalidateQueries({ queryKey: keys.profile });
    },
  });
  const saveMethod = useMutation({
    mutationFn: api.payments.saveMethod,
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.savedMethods }),
  });
  const removeMethod = useMutation({
    mutationFn: api.payments.removeMethod,
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.savedMethods }),
  });
  return { subscribe, cancel, saveMethod, removeMethod };
}

export function useNotificationMutations() {
  const client = useQueryClient();
  const markRead = useMutation({
    mutationFn: (id: string) => api.notifications.markRead(id),
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.inbox }),
  });
  const markAllRead = useMutation({
    mutationFn: api.notifications.markAllRead,
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.inbox }),
  });
  return { markRead, markAllRead };
}

export function useProfileMutations() {
  const client = useQueryClient();
  const updatePhone = useMutation({
    mutationFn: (phone: string) => api.me.updatePhone(phone),
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.profile }),
  });
  const updatePreferences = useMutation({
    mutationFn: (input: { emailOptIn: boolean; pushOptIn: boolean }) =>
      api.me.updatePreferences(input.emailOptIn, input.pushOptIn),
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.profile }),
  });
  return { updatePhone, updatePreferences };
}

export function useAdminMutations() {
  const client = useQueryClient();
  const cancelBooking = useMutation({
    mutationFn: (input: { id: string; reason: string }) =>
      api.admin.cancelBooking(input.id, input.reason),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: keys.adminBookingsAll });
      void client.invalidateQueries({ queryKey: keys.adminDashboard });
    },
  });
  const updateTier = useMutation({
    mutationFn: (input: { code: string; values: Parameters<typeof api.admin.updateTier>[1] }) =>
      api.admin.updateTier(input.code, input.values),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: keys.adminTiers });
      void client.invalidateQueries({ queryKey: keys.tiers });
    },
  });
  const createRule = useMutation({
    mutationFn: (input: PricingRuleInput) => api.admin.createPricingRule(input),
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.adminPricing }),
  });
  const updateRule = useMutation({
    mutationFn: (input: { id: string; values: PricingRuleInput }) =>
      api.admin.updatePricingRule(input.id, input.values),
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.adminPricing }),
  });
  const deleteRule = useMutation({
    mutationFn: (id: string) => api.admin.deletePricingRule(id),
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.adminPricing }),
  });
  const retryDeadLetter = useMutation({
    mutationFn: (id: string) => api.admin.retryDeadLetter(id),
    onSuccess: () => void client.invalidateQueries({ queryKey: keys.adminOutbox }),
  });
  return { cancelBooking, updateTier, createRule, updateRule, deleteRule, retryDeadLetter };
}
