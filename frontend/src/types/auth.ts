/**
 * Shared TypeScript types for authentication state.
 */

export type UserRole =
  | 'ADMIN'
  | 'DEPARTMENT_HEAD'
  | 'TEAM_HEAD'
  | 'EMPLOYEE';

/** The authenticated user's profile (from /auth/me or embedded in AuthResponse). */
export interface UserProfile {
  id:          number;
  email:       string;
  fullName:    string;
  employeeId?: string;
  role:        UserRole;
  active:      boolean;
  createdAt:   string;
}

/** Response body from /auth/login and /auth/refresh. */
export interface AuthResponse {
  accessToken:      string;
  refreshToken:     string;
  tokenType:        string;
  expiresInSeconds: number;
  // Embedded user profile fields
  userId:           number;
  email:            string;
  fullName:         string;
  role:             UserRole;
  active:           boolean;
}

/** The shape of the global auth context value. */
export interface AuthContextValue {
  user:          UserProfile | null;
  isAuthenticated: boolean;
  isLoading:     boolean;
  login:         (email: string, password: string) => Promise<void>;
  logout:        () => void;
  refreshTokens: () => Promise<boolean>;
}
