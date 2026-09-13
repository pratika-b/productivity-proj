import { createContext, useCallback, useEffect, useReducer, useRef } from 'react';
import type { AuthContextValue, AuthResponse, UserProfile } from '../types/auth';
import { authApi } from '../api/authApi';
import { tokenStorage } from '../api/axiosInstance';

// ── State ─────────────────────────────────────────────────────────────

interface AuthState {
  user:      UserProfile | null;
  isLoading: boolean;
}

type AuthAction =
  | { type: 'SET_USER';    payload: UserProfile }
  | { type: 'CLEAR_USER' }
  | { type: 'SET_LOADING'; payload: boolean };

function authReducer(state: AuthState, action: AuthAction): AuthState {
  switch (action.type) {
    case 'SET_USER':    return { ...state, user: action.payload, isLoading: false };
    case 'CLEAR_USER':  return { user: null, isLoading: false };
    case 'SET_LOADING': return { ...state, isLoading: action.payload };
    default:            return state;
  }
}

// ── Context ───────────────────────────────────────────────────────────

export const AuthContext = createContext<AuthContextValue | null>(null);

// ── Provider ──────────────────────────────────────────────────────────

/**
 * Global authentication provider.
 *
 * Responsibilities:
 *  - On mount: restore session from localStorage tokens by calling /auth/me.
 *  - login(): calls POST /auth/login, stores tokens, sets user state.
 *  - logout(): clears tokens and user state.
 *  - refreshTokens(): transparently refreshes the access token (called by axiosInstance).
 */
export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [state, dispatch] = useReducer(authReducer, { user: null, isLoading: true });
  const initialized = useRef(false);

  // ── Restore session on mount ────────────────────────────────────────

  useEffect(() => {
    if (initialized.current) return;
    initialized.current = true;

    const restoreSession = async () => {
      const accessToken = tokenStorage.getAccess();
      if (!accessToken) {
        dispatch({ type: 'SET_LOADING', payload: false });
        return;
      }
      try {
        const user = await authApi.me();
        dispatch({ type: 'SET_USER', payload: user });
      } catch {
        // Token invalid/expired — try to refresh
        const refreshToken = tokenStorage.getRefresh();
        if (refreshToken) {
          try {
            const auth = await authApi.refresh(refreshToken);
            tokenStorage.setTokens(auth.accessToken, auth.refreshToken);
            const user = await authApi.me();
            dispatch({ type: 'SET_USER', payload: user });
          } catch {
            tokenStorage.clearTokens();
            dispatch({ type: 'CLEAR_USER' });
          }
        } else {
          tokenStorage.clearTokens();
          dispatch({ type: 'CLEAR_USER' });
        }
      }
    };

    restoreSession();
  }, []);

  // ── Login ─────────────────────────────────────────────────────────

  const login = useCallback(async (email: string, password: string) => {
    dispatch({ type: 'SET_LOADING', payload: true });
    try {
      const auth: AuthResponse = await authApi.login({ email, password });
      tokenStorage.setTokens(auth.accessToken, auth.refreshToken);

      // Build UserProfile from the embedded fields in AuthResponse
      const user: UserProfile = {
        id:       auth.userId,
        email:    auth.email,
        fullName: auth.fullName,
        role:     auth.role,
        active:   auth.active,
        createdAt: new Date().toISOString(),
      };
      dispatch({ type: 'SET_USER', payload: user });
    } catch (error) {
      dispatch({ type: 'SET_LOADING', payload: false });
      throw error;   // Let the login page surface the error message
    }
  }, []);

  // ── Logout ────────────────────────────────────────────────────────

  const logout = useCallback(() => {
    tokenStorage.clearTokens();
    dispatch({ type: 'CLEAR_USER' });
  }, []);

  // ── Refresh tokens ────────────────────────────────────────────────

  const refreshTokens = useCallback(async (): Promise<boolean> => {
    const refreshToken = tokenStorage.getRefresh();
    if (!refreshToken) return false;
    try {
      const auth = await authApi.refresh(refreshToken);
      tokenStorage.setTokens(auth.accessToken, auth.refreshToken);
      return true;
    } catch {
      logout();
      return false;
    }
  }, [logout]);

  // ── Context value ─────────────────────────────────────────────────

  const value: AuthContextValue = {
    user:            state.user,
    isAuthenticated: !!state.user,
    isLoading:       state.isLoading,
    login,
    logout,
    refreshTokens,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
