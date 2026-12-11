import React from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, Bell, CheckCircle2, Info } from 'lucide-react';
import { adminApi } from '../api/adminApi';
import { AdminNotification } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';

export const NotificationsPage: React.FC = () => {
  const { data, isLoading, refetch } = useQuery<{ unreadCount: number; items: AdminNotification[] }>({
    queryKey: ['admin-notifications'],
    queryFn: async () => (await adminApi.get('/admin/notifications')).data.data,
  });

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white">Operational Notifications</h1>
          <p className="text-xs text-slate-400 mt-1">Live alerts generated from pending orders, refunds, low stock, and unread messages.</p>
        </div>
        <button onClick={() => refetch()} className="admin-btn-secondary">Refresh</button>
      </div>

      {isLoading ? <LoadingSpinner /> : (data?.items || []).length === 0 ? (
        <div className="admin-card p-8 text-center space-y-2 text-xs">
          <CheckCircle2 className="w-8 h-8 text-emerald-400 mx-auto" />
          <p className="font-bold text-white">All Clear</p>
          <p className="text-slate-400">No pending alerts require immediate administrator attention.</p>
        </div>
      ) : (
        <div className="space-y-3">
          {data?.items.map((n) => (
            <Link
              key={n.id}
              to={n.route}
              className="admin-card p-5 flex items-start justify-between gap-4 hover:border-amber-500/50 transition-colors"
            >
              <div className="flex items-start gap-3">
                {n.severity === 'CRITICAL' ? (
                  <AlertTriangle className="w-5 h-5 text-rose-400 shrink-0 mt-0.5" />
                ) : n.severity === 'WARNING' ? (
                  <Bell className="w-5 h-5 text-amber-400 shrink-0 mt-0.5" />
                ) : (
                  <Info className="w-5 h-5 text-sky-400 shrink-0 mt-0.5" />
                )}
                <div>
                  <p className="text-sm font-bold text-white">{n.title}</p>
                  <p className="text-xs text-slate-400 mt-0.5">{n.message}</p>
                </div>
              </div>
              <span className="text-xs font-semibold text-amber-400 shrink-0">Open &rarr;</span>
            </Link>
          ))}
        </div>
      )}
    </div>
  );
};
