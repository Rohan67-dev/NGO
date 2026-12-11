import { create } from 'zustand';
import { AdminUser } from '../types';
import { adminApi, setAdminUnauthorizedHandler } from '../api/adminApi';

interface AdminAuthState {
  user: AdminUser | null;
  permissions: string[];
  expiresAt: string | null;
  isAuthenticated: boolean;
  initialized: boolean;
  setSession: (user: AdminUser, permissions: string[], expiresAt?: string | null) => void;
  clearSession: () => void;
  bootstrap: () => Promise<void>;
  logout: () => Promise<void>;
  hasPermission: (permission?: string) => boolean;
}

export const useAdminAuthStore = create<AdminAuthState>((set, get) => ({
  user: null,
  permissions: [],
  expiresAt: null,
  isAuthenticated: false,
  initialized: false,

  setSession: (user, permissions, expiresAt = null) =>
    set({
      user,
      permissions,
      expiresAt: expiresAt ?? get().expiresAt,
      isAuthenticated: true,
      initialized: true,
    }),

  clearSession: () =>
    set({
      user: null,
      permissions: [],
      expiresAt: null,
      isAuthenticated: false,
      initialized: true,
    }),

  bootstrap: async () => {
    try {
      const res = await adminApi.get('/admin/auth/me');
      const data = res.data.data;
      set({
        user: data.user,
        permissions: data.permissions || [],
        expiresAt: data.expiresAt || null,
        isAuthenticated: true,
        initialized: true,
      });
    } catch {
      set({
        user: null,
        permissions: [],
        expiresAt: null,
        isAuthenticated: false,
        initialized: true,
      });
    }
  },

  logout: async () => {
    try {
      await adminApi.post('/admin/auth/logout');
    } catch {
      // Clear client state even if session already expired
    } finally {
      get().clearSession();
    }
  },

  hasPermission: (permission?: string) => {
    if (!permission) return get().isAuthenticated;
    return get().permissions.includes(permission);
  },
}));

setAdminUnauthorizedHandler(() => useAdminAuthStore.getState().clearSession());
