import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import type { UserRole } from '../../types/auth';
import Loading from '../ui/Loading';

interface ProtectedRouteProps {
  children:       React.ReactNode;
  /** If specified, only users with one of these roles can access the route. */
  allowedRoles?:  UserRole[];
}

/**
 * Guards a route against unauthenticated and unauthorized access.
 *
 * Behavior:
 *  - While session is restoring → show full-page loader (prevents flash of login page).
 *  - Not authenticated → redirect to /login (preserving the attempted URL in state).
 *  - Authenticated but wrong role → redirect to /unauthorized.
 *  - Authenticated with correct role → render children.
 *
 * @example
 * // Only ADMIN can access
 * <Route path="/admin/users" element={
 *   <ProtectedRoute allowedRoles={['ADMIN']}>
 *     <UserListPage />
 *   </ProtectedRoute>
 * } />
 */
export default function ProtectedRoute({ children, allowedRoles }: ProtectedRouteProps) {
  const { isAuthenticated, isLoading, user } = useAuth();
  const location = useLocation();

  if (isLoading) {
    return <Loading variant="page" text="Restoring session…" />;
  }

  if (!isAuthenticated) {
    return (
      <Navigate
        to="/login"
        state={{ from: location }}   // so LoginPage can redirect back after login
        replace
      />
    );
  }

  if (allowedRoles && user && !allowedRoles.includes(user.role)) {
    return <Navigate to="/unauthorized" replace />;
  }

  return <>{children}</>;
}
