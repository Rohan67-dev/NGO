import React, { useState } from 'react';
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { ShieldCheck, Lock, Mail, Eye, EyeOff, ArrowRight } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { useAdminAuthStore } from '../store/useAdminAuthStore';

export const AdminLoginPage: React.FC = () => {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [loading, setLoading] = useState(false);

  const { isAuthenticated, initialized, setSession } = useAdminAuthStore();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const rawRedirect = searchParams.get('redirect') || '/';
  const redirect = rawRedirect.startsWith('/') && !rawRedirect.startsWith('//') ? rawRedirect : '/';

  if (initialized && isAuthenticated) {
    return <Navigate to={redirect} replace />;
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    setLoading(true);
    try {
      const res = await adminApi.post('/admin/auth/login', {
        email: email.trim(),
        password,
      });
      const data = res.data.data;
      setSession(data.user, data.permissions || [], data.expiresAt || null);
      navigate(redirect, { replace: true });
    } catch (err) {
      setErrorMsg(getErrorMessage(err, 'Unable to sign in'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-950 flex items-center justify-center p-4">
      <div className="w-full max-w-md bg-slate-900 border border-slate-800 rounded-3xl p-8 shadow-2xl space-y-6">
        <div className="text-center space-y-2">
          <div className="w-12 h-12 rounded-2xl bg-amber-500/15 border border-amber-500/30 text-amber-400 flex items-center justify-center mx-auto">
            <ShieldCheck className="w-6 h-6" />
          </div>
          <p className="text-[10px] uppercase tracking-[0.25em] font-bold text-amber-400">
            WARLI HERITAGE &bull; AASHA FOUNDATION
          </p>
          <h1 className="font-heading text-2xl font-bold text-white">Administrator Portal</h1>
          <p className="text-xs text-slate-400">
            Restricted operations console. Authorized staff credentials required.
          </p>
        </div>

        {errorMsg && (
          <div role="alert" className="bg-rose-950/70 border border-rose-800 text-rose-200 text-xs p-3.5 rounded-xl">
            {errorMsg}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label htmlFor="admin-email" className="admin-label">Staff Email</label>
            <div className="relative">
              <input
                id="admin-email"
                type="email"
                required
                autoComplete="username"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="staff@ngo-domain.org"
                className="admin-input pl-9"
              />
              <Mail className="w-4 h-4 text-slate-500 absolute left-3 top-2.5" />
            </div>
          </div>

          <div>
            <label htmlFor="admin-password" className="admin-label">Password</label>
            <div className="relative">
              <input
                id="admin-password"
                type={showPassword ? 'text' : 'password'}
                required
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                className="admin-input pl-9 pr-10"
              />
              <Lock className="w-4 h-4 text-slate-500 absolute left-3 top-2.5" />
              <button
                type="button"
                onClick={() => setShowPassword((v) => !v)}
                className="absolute right-3 top-2.5 text-slate-500 hover:text-slate-300"
                aria-label={showPassword ? 'Hide password' : 'Show password'}
              >
                {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
              </button>
            </div>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="w-full admin-btn-primary py-3 flex items-center justify-center gap-2"
          >
            <span>{loading ? 'Authenticating…' : 'Sign In to Admin Portal'}</span>
            <ArrowRight className="w-4 h-4" />
          </button>
        </form>

        <div className="border-t border-slate-800 pt-4 text-[11px] text-slate-500 text-center space-y-1">
          <p>Protected by HttpOnly cookie sessions, rate limiting, and server-side RBAC.</p>
          <p>Customer accounts cannot access this portal.</p>
        </div>
      </div>
    </div>
  );
};
