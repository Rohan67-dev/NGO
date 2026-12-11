import React, { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ShieldCheck } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { useAdminAuthStore } from '../store/useAdminAuthStore';
import { toast } from '../store/useToastStore';
import { formatDateTime } from '../lib/format';

export const SettingsPage: React.FC = () => {
  const { user, expiresAt, hasPermission, setSession, permissions, logout } = useAdminAuthStore();
  const isSuperAdmin = hasPermission('SETTINGS_MANAGE');

  const [profile, setProfile] = useState({ firstName: user?.firstName || '', lastName: user?.lastName || '', phone: user?.phone || '' });
  const [passwords, setPasswords] = useState({ currentPassword: '', newPassword: '' });
  const [prefs, setPrefs] = useState<Record<string, string>>({});
  const [savingProfile, setSavingProfile] = useState(false);
  const [savingPw, setSavingPw] = useState(false);

  const { data: settingsData } = useQuery<{ preferences: Record<string, string>; security: Record<string, unknown> }>({
    queryKey: ['admin-settings'],
    queryFn: async () => (await adminApi.get('/admin/settings')).data.data,
  });

  useEffect(() => {
    if (settingsData?.preferences) {
      setPrefs(settingsData.preferences);
    }
  }, [settingsData]);

  const saveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingProfile(true);
    try {
      const res = await adminApi.put('/admin/auth/profile', profile);
      const data = res.data.data;
      setSession(data.user, data.permissions || permissions, expiresAt);
      toast.success('Profile updated');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSavingProfile(false);
    }
  };

  const changePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingPw(true);
    try {
      await adminApi.put('/admin/auth/password', passwords);
      toast.success('Password updated and session refreshed');
      setPasswords({ currentPassword: '', newPassword: '' });
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSavingPw(false);
    }
  };

  const savePlatformPrefs = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await adminApi.put('/admin/settings', prefs);
      toast.success('Platform preferences saved');
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Administrator Settings</h1>
        <p className="text-xs text-slate-400 mt-1">Manage your profile, password, active session, and platform operational preferences.</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 text-xs">
        <form onSubmit={saveProfile} className="admin-card p-6 space-y-4">
          <h2 className="text-sm font-bold text-white">Administrator Profile</h2>
          <div className="grid grid-cols-2 gap-3">
            <div><label className="admin-label">First Name</label><input required value={profile.firstName} onChange={(e) => setProfile({ ...profile, firstName: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Last Name</label><input required value={profile.lastName} onChange={(e) => setProfile({ ...profile, lastName: e.target.value })} className="admin-input" /></div>
          </div>
          <div><label className="admin-label">Email</label><input disabled value={user?.email || ''} className="admin-input opacity-60" /></div>
          <div><label className="admin-label">Phone</label><input value={profile.phone} onChange={(e) => setProfile({ ...profile, phone: e.target.value })} className="admin-input" /></div>
          <button type="submit" disabled={savingProfile} className="admin-btn-primary">Save Profile</button>
        </form>

        <form onSubmit={changePassword} className="admin-card p-6 space-y-4">
          <h2 className="text-sm font-bold text-white">Change Password</h2>
          <div><label className="admin-label">Current Password</label><input required type="password" value={passwords.currentPassword} onChange={(e) => setPasswords({ ...passwords, currentPassword: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">New Password (min 8 chars)</label><input required minLength={8} type="password" value={passwords.newPassword} onChange={(e) => setPasswords({ ...passwords, newPassword: e.target.value })} className="admin-input" /></div>
          <button type="submit" disabled={savingPw} className="admin-btn-primary">Update Password</button>
        </form>

        <div className="admin-card p-6 space-y-3">
          <h2 className="text-sm font-bold text-white flex items-center gap-2"><ShieldCheck className="w-4 h-4 text-emerald-400" /> Session &amp; Security Posture</h2>
          <p className="text-slate-400">Role: <strong className="text-amber-300">{user?.role}</strong></p>
          <p className="text-slate-400">Session Expires: <strong className="text-white">{expiresAt ? formatDateTime(expiresAt) : 'Cookie active (8h)'}</strong></p>
          {settingsData?.security && (
            <ul className="space-y-1 text-slate-300 pt-1">
              <li>HttpOnly Cookie Auth: <strong>{String(settingsData.security.httpOnlyCookieEnabled)}</strong></li>
              <li>Login Rate Limiting: <strong>{String(settingsData.security.rateLimitingEnabled)}</strong></li>
              <li>Razorpay Configured: <strong>{String(settingsData.security.razorpayConfigured)}</strong></li>
            </ul>
          )}
          <button onClick={() => logout()} className="admin-btn-secondary mt-2">Invalidate Session &amp; Sign Out</button>
        </div>

        {isSuperAdmin && (
          <form onSubmit={savePlatformPrefs} className="admin-card p-6 space-y-4">
            <h2 className="text-sm font-bold text-white">Super Admin Platform Preferences</h2>
            <div>
              <label className="admin-label">Low Stock Alert Threshold</label>
              <input type="number" min="1" value={prefs.lowStockThreshold || '10'} onChange={(e) => setPrefs({ ...prefs, lowStockThreshold: e.target.value })} className="admin-input" />
            </div>
            <div>
              <label className="admin-label">Operational Notice</label>
              <input value={prefs.adminSessionNote || ''} onChange={(e) => setPrefs({ ...prefs, adminSessionNote: e.target.value })} placeholder="Internal note for staff…" className="admin-input" />
            </div>
            <button type="submit" className="admin-btn-primary">Save Platform Settings</button>
          </form>
        )}
      </div>
    </div>
  );
};
