import axios, { AxiosError } from 'axios';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api';

/**
 * Dedicated Axios client for the standalone Admin Portal.
 * Uses HttpOnly cookie authentication (withCredentials: true) - never stores JWTs in localStorage.
 */
export const adminApi = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
});

let onSessionExpired: (() => void) | null = null;
export const setAdminUnauthorizedHandler = (handler: () => void) => {
  onSessionExpired = handler;
};

adminApi.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const url = error.config?.url || '';
    const isAuthEndpoint = url.includes('/admin/auth/login') || url.includes('/admin/auth/me');
    if (error.response?.status === 401 && !isAuthEndpoint) {
      onSessionExpired?.();
    }
    return Promise.reject(error);
  }
);

export const getErrorMessage = (error: unknown, fallback = 'Request failed. Please try again.'): string => {
  if (axios.isAxiosError(error)) {
    if (!error.response) {
      return 'Cannot reach the backend API. Verify the backend server is running.';
    }
    const data = error.response.data as { message?: string; errors?: string[] } | undefined;
    if (data?.errors && data.errors.length > 0) {
      return `${data.message || 'Validation failed'}: ${data.errors.join('; ')}`;
    }
    if (data?.message) return data.message;
  }
  if (error instanceof Error && error.message) return error.message;
  return fallback;
};
