import axios from 'axios';

/**
 * Token storage keys — stored in localStorage.
 *
 * Trade-off note: localStorage is accessible to JavaScript (XSS risk),
 * but httpOnly cookies require server-side cookie management.
 * For this MVP, localStorage is acceptable. Phase 7 can migrate to httpOnly
 * cookies with a backend `/auth/cookie` endpoint.
 */
export const TOKEN_KEYS = {
  ACCESS:  'athena_access_token',
  REFRESH: 'athena_refresh_token',
} as const;

// ── Token helpers ─────────────────────────────────────────────────────

export const tokenStorage = {
  getAccess:    ()     => localStorage.getItem(TOKEN_KEYS.ACCESS),
  getRefresh:   ()     => localStorage.getItem(TOKEN_KEYS.REFRESH),
  setTokens:    (a: string, r: string) => {
    localStorage.setItem(TOKEN_KEYS.ACCESS, a);
    localStorage.setItem(TOKEN_KEYS.REFRESH, r);
  },
  clearTokens:  ()     => {
    localStorage.removeItem(TOKEN_KEYS.ACCESS);
    localStorage.removeItem(TOKEN_KEYS.REFRESH);
  },
};

// ── Axios instance ────────────────────────────────────────────────────

const axiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api',
  timeout: 15_000,
  headers: {
    'Content-Type': 'application/json',
    Accept:         'application/json',
  },
});

// ── Request interceptor — attach JWT ─────────────────────────────────

axiosInstance.interceptors.request.use(
  (config) => {
    const token = tokenStorage.getAccess();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error),
);

// ── Response interceptor — handle 401 (token expiry) ─────────────────

let isRefreshing = false;
let failedQueue: Array<{
  resolve: (value: unknown) => void;
  reject:  (reason?: unknown) => void;
}> = [];

const processQueue = (error: unknown, token: string | null = null) => {
  failedQueue.forEach((p) => {
    if (error) {
      p.reject(error);
    } else {
      p.resolve(token);
    }
  });
  failedQueue = [];
};

axiosInstance.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;

    // Attempt silent token refresh on 401, but not for the refresh endpoint itself
    if (
      error.response?.status === 401 &&
      !originalRequest._retry &&
      !originalRequest.url?.includes('/auth/refresh') &&
      !originalRequest.url?.includes('/auth/login')
    ) {
      if (isRefreshing) {
        // Queue requests that come in while refresh is in progress
        return new Promise((resolve, reject) => {
          failedQueue.push({ resolve, reject });
        }).then((token) => {
          originalRequest.headers.Authorization = `Bearer ${token}`;
          return axiosInstance(originalRequest);
        });
      }

      originalRequest._retry = true;
      isRefreshing = true;

      const refreshToken = tokenStorage.getRefresh();
      if (!refreshToken) {
        isRefreshing = false;
        tokenStorage.clearTokens();
        window.location.href = '/login';
        return Promise.reject(error);
      }

      try {
        const res = await axiosInstance.post<{
          data: { accessToken: string; refreshToken: string };
        }>('/auth/refresh', { refreshToken });

        const { accessToken, refreshToken: newRefresh } = res.data.data;
        tokenStorage.setTokens(accessToken, newRefresh);
        processQueue(null, accessToken);

        originalRequest.headers.Authorization = `Bearer ${accessToken}`;
        return axiosInstance(originalRequest);
      } catch (refreshError) {
        processQueue(refreshError, null);
        tokenStorage.clearTokens();
        window.location.href = '/login';
        return Promise.reject(refreshError);
      } finally {
        isRefreshing = false;
      }
    }

    return Promise.reject(error);
  },
);

export default axiosInstance;
