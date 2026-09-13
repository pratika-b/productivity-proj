import { useContext } from 'react';
import { AuthContext } from '../contexts/AuthContext';
import type { AuthContextValue, UserRole } from '../types/auth';

/**
 * Hook to access the global authentication context.
 *
 * Must be used inside an <AuthProvider>.
 *
 * @example
 * const { user, isAuthenticated, login, logout } = useAuth();
 */
export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within an <AuthProvider>');
  }
  return ctx;
}

/**
 * Convenience hook — returns true if the current user has the given role.
 *
 * @example
 * const isAdmin = useHasRole('ADMIN');
 */
export function useHasRole(role: UserRole): boolean {
  const { user } = useAuth();
  return user?.role === role;
}

/**
 * Returns true if the user is ADMIN or DEPARTMENT_HEAD.
 * Useful for sections visible to both.
 */
export function useIsManager(): boolean {
  const { user } = useAuth();
  return user?.role === 'ADMIN' || user?.role === 'DEPARTMENT_HEAD' || user?.role === 'TEAM_HEAD';
}
