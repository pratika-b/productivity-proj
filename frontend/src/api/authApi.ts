import axiosInstance from './axiosInstance';
import type { AuthResponse, UserProfile } from '../types/auth';

/**
 * Auth API functions.
 * All return the raw `data` field of the ApiResponse envelope.
 */

export interface LoginCredentials {
  email:    string;
  password: string;
}

export const authApi = {
  /**
   * POST /auth/login — exchange credentials for tokens.
   */
  login: async (credentials: LoginCredentials): Promise<AuthResponse> => {
    const response = await axiosInstance.post<{ success: boolean; data: AuthResponse }>(
      '/auth/login',
      credentials,
    );
    return response.data.data;
  },

  /**
   * POST /auth/refresh — obtain a new access token using the refresh token.
   */
  refresh: async (refreshToken: string): Promise<AuthResponse> => {
    const response = await axiosInstance.post<{ success: boolean; data: AuthResponse }>(
      '/auth/refresh',
      { refreshToken },
    );
    return response.data.data;
  },

  /**
   * GET /auth/me — fetch the current authenticated user's profile.
   */
  me: async (): Promise<UserProfile> => {
    const response = await axiosInstance.get<{ success: boolean; data: UserProfile }>(
      '/auth/me',
    );
    return response.data.data;
  },
};
