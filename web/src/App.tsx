import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import type { ReactNode } from 'react';
import { useAuth } from './auth/AuthProvider';
import { Shell } from './layout/Shell';
import { BookingsPage } from './pages/Bookings';
import { CataloguePage } from './pages/Catalogue';
import { ClassesPage } from './pages/Classes';
import { CourtDayPage } from './pages/CourtDay';
import { LoginPage } from './pages/Login';
import { MembershipPage } from './pages/Membership';
import { NotFoundPage } from './pages/NotFound';
import { NotificationsPage } from './pages/Notifications';
import { ProfilePage } from './pages/Profile';
import { WaitlistPage } from './pages/Waitlist';
import { AdminAuditPage } from './pages/admin/AdminAudit';
import { AdminBookingsPage } from './pages/admin/AdminBookings';
import { AdminDashboardPage } from './pages/admin/AdminDashboard';
import { AdminLayout } from './pages/admin/AdminLayout';
import { AdminOutboxPage } from './pages/admin/AdminOutbox';
import { AdminPricingPage } from './pages/admin/AdminPricing';
import { AdminTiersPage } from './pages/admin/AdminTiers';

/** Sends visitors to the sign-in page and brings them back afterwards. */
function RequireAuth({ children, admin = false }: { children: ReactNode; admin?: boolean }) {
  const { isAuthenticated, isAdmin } = useAuth();
  const location = useLocation();

  if (!isAuthenticated) {
    const next = encodeURIComponent(location.pathname + location.search);
    return <Navigate to={`/login?next=${next}`} replace />;
  }
  if (admin && !isAdmin) {
    return <Navigate to="/" replace />;
  }
  return <>{children}</>;
}

export function App() {
  return (
    <Routes>
      <Route element={<Shell />}>
        <Route index element={<CataloguePage />} />
        <Route path="courts/:courtId" element={<CourtDayPage />} />
        <Route path="classes" element={<ClassesPage />} />
        <Route path="login" element={<LoginPage />} />
        <Route
          path="bookings"
          element={
            <RequireAuth>
              <BookingsPage />
            </RequireAuth>
          }
        />
        <Route
          path="waitlist"
          element={
            <RequireAuth>
              <WaitlistPage />
            </RequireAuth>
          }
        />
        <Route
          path="membership"
          element={
            <RequireAuth>
              <MembershipPage />
            </RequireAuth>
          }
        />
        <Route
          path="notifications"
          element={
            <RequireAuth>
              <NotificationsPage />
            </RequireAuth>
          }
        />
        <Route
          path="profile"
          element={
            <RequireAuth>
              <ProfilePage />
            </RequireAuth>
          }
        />
        <Route
          path="admin"
          element={
            <RequireAuth admin>
              <AdminLayout />
            </RequireAuth>
          }
        >
          <Route index element={<AdminDashboardPage />} />
          <Route path="bookings" element={<AdminBookingsPage />} />
          <Route path="tiers" element={<AdminTiersPage />} />
          <Route path="pricing" element={<AdminPricingPage />} />
          <Route path="audit" element={<AdminAuditPage />} />
          <Route path="outbox" element={<AdminOutboxPage />} />
        </Route>
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
