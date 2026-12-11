import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { ShieldAlert } from 'lucide-react';
import { useAdminAuthStore } from '../store/useAdminAuthStore';
import { LoadingSpinner } from './LoadingSpinner';

interface Props {
  permission?: string;
  children: React.ReactNode;
}

export const ProtectedAdminRoute: React.FC<Props> = ({ permission, children }) => {
  const { initialized, isAuthenticated, hasPermission } = useAdminAuthStore();
  const location = useLocation();

  if (!initialized) {
    return (
      <div className="min-h-screen bg-slate-950 flex items-center justify-center">
        <LoadingSpinner label="Verifying administrator session…" />
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to={`/login?redirect=${encodeURIComponent(location.pathname + location.search)}`} replace />;
  }

  if (permission && !hasPermission(permission)) {
    return (
      <div className="admin-card p-8 text-center space-y-3 max-w-md mx-auto mt-12">
        <ShieldAlert className="w-8 h-8 text-rose-400 mx-auto" />
        <h2 className="text-lg font-bold text-white">Permission Required</h2>
        <p className="text-xs text-slate-400">
          Your role does not grant access to this module (<code className="text-amber-400">{permission}</code>).
        </p>
      </div>
    );
  }

  return <>{children}</>;
};
