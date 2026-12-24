import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, Bell, CheckCircle2, Info, Mail, RefreshCw } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { AdminNotification, EmailNotificationLog, Page } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { toast } from '../store/useToastStore';
import { formatDateTime } from '../lib/format';
import { useAdminAuthStore } from '../store/useAdminAuthStore';

interface EmailDeliveryResponse {
  logs: Page<EmailNotificationLog>;
  summary: { sent: number; pending: number; failed: number; total: number };
  smtpConfigured: boolean;
}

export const NotificationsPage: React.FC = () => {
  const canViewEmailLogs = useAdminAuthStore((s) => s.hasPermission('PURCHASE_REPORTS'));
  const [statusFilter, setStatusFilter] = useState('');
  const [emailPage, setEmailPage] = useState(0);
  const [retryingId, setRetryingId] = useState<number | null>(null);

  const { data, isLoading, refetch } = useQuery<{ unreadCount: number; items: AdminNotification[] }>({
    queryKey: ['admin-notifications'],
    queryFn: async () => (await adminApi.get('/admin/notifications')).data.data,
  });

  const { data: emailData, isLoading: emailLoading, refetch: refetchEmails } = useQuery<EmailDeliveryResponse>({
    queryKey: ['admin-email-notifications', statusFilter, emailPage],
    queryFn: async () =>
      (await adminApi.get('/admin/notifications/emails', {
        params: { status: statusFilter || undefined, page: emailPage, size: 20 },
      })).data.data,
    enabled: canViewEmailLogs,
  });

  const handleRetryEmail = async (id: number) => {
    setRetryingId(id);
    try {
      await adminApi.post(`/admin/notifications/emails/${id}/retry`);
      toast.success('Email delivery retry triggered');
      refetchEmails();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setRetryingId(null);
    }
  };

  return (
    <div className="space-y-8">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white">Notification Status &amp; Operational Alerts</h1>
          <p className="text-xs text-slate-400 mt-1">
            Live alerts for orders, Excel sync, low stock, and automated email delivery logs.
          </p>
        </div>
        <button
          onClick={() => {
            refetch();
            if (canViewEmailLogs) refetchEmails();
          }}
          className="admin-btn-secondary flex items-center gap-1.5"
        >
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {isLoading ? <LoadingSpinner /> : (data?.items || []).length === 0 ? (
        <div className="admin-card p-6 text-center space-y-2 text-xs">
          <CheckCircle2 className="w-7 h-7 text-emerald-400 mx-auto" />
          <p className="font-bold text-white">All Clear</p>
          <p className="text-slate-400">No pending operational alerts require immediate administrator attention.</p>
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

      {canViewEmailLogs && (
        <div className="space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div>
              <h2 className="font-heading text-lg font-bold text-white flex items-center gap-2">
                <Mail className="w-5 h-5 text-amber-400" /> Email Delivery Status
              </h2>
              <p className="text-xs text-slate-400">
                SMTP Status:{' '}
                <span className={emailData?.smtpConfigured ? 'text-emerald-400 font-semibold' : 'text-amber-400 font-semibold'}>
                  {emailData?.smtpConfigured ? 'Configured' : 'Not configured (emails queued for retry until MAIL_ENABLED=true)'}
                </span>
              </p>
            </div>
            <select
              value={statusFilter}
              onChange={(e) => { setStatusFilter(e.target.value); setEmailPage(0); }}
              className="admin-input w-44 text-xs"
            >
              <option value="">All Delivery Statuses</option>
              <option value="SENT">Sent</option>
              <option value="PENDING">Pending</option>
              <option value="FAILED">Failed</option>
            </select>
          </div>

          {emailData?.summary && (
            <div className="grid grid-cols-2 md:grid-cols-4 gap-3 text-xs">
              <div className="admin-card p-3"><span className="text-slate-400">Total Queued</span><p className="text-lg font-bold text-white">{emailData.summary.total}</p></div>
              <div className="admin-card p-3"><span className="text-emerald-400">Sent</span><p className="text-lg font-bold text-white">{emailData.summary.sent}</p></div>
              <div className="admin-card p-3"><span className="text-amber-400">Pending</span><p className="text-lg font-bold text-white">{emailData.summary.pending}</p></div>
              <div className="admin-card p-3"><span className="text-rose-400">Failed</span><p className="text-lg font-bold text-white">{emailData.summary.failed}</p></div>
            </div>
          )}

          {emailLoading ? <LoadingSpinner /> : (
            <div className="admin-card overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs text-slate-300">
                  <thead className="bg-slate-950/80 text-[10px] uppercase text-slate-500">
                    <tr>
                      <th className="p-3">Time</th>
                      <th className="p-3">Event</th>
                      <th className="p-3">Recipient</th>
                      <th className="p-3">Subject</th>
                      <th className="p-3">Status</th>
                      <th className="p-3">Attempts</th>
                      <th className="p-3">Action</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/80">
                    {(emailData?.logs?.content || []).map((n) => (
                      <tr key={n.id} className="hover:bg-slate-900/50">
                        <td className="p-3 whitespace-nowrap">{formatDateTime(n.createdAt)}</td>
                        <td className="p-3 whitespace-nowrap font-mono text-[11px]">{n.eventType}</td>
                        <td className="p-3">
                          <p className="text-white">{n.recipientEmail}</p>
                          <p className="text-[10px] text-slate-500">{n.recipientRole}</p>
                        </td>
                        <td className="p-3 max-w-xs truncate" title={n.lastError || n.subject}>
                          <p className="truncate">{n.subject}</p>
                          {n.lastError && <p className="text-[10px] text-rose-400 truncate">{n.lastError}</p>}
                        </td>
                        <td className="p-3 whitespace-nowrap">
                          <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                            n.status === 'SENT' ? 'bg-emerald-500/20 text-emerald-300'
                              : n.status === 'FAILED' ? 'bg-rose-500/20 text-rose-300'
                                : 'bg-amber-500/20 text-amber-300'
                          }`}>{n.status}</span>
                        </td>
                        <td className="p-3 whitespace-nowrap">{n.attempts}/{n.maxAttempts}</td>
                        <td className="p-3 whitespace-nowrap">
                          {n.status !== 'SENT' && (
                            <button
                              onClick={() => handleRetryEmail(n.id)}
                              disabled={retryingId === n.id}
                              className="text-amber-400 hover:underline font-semibold"
                            >
                              {retryingId === n.id ? 'Retrying…' : 'Retry'}
                            </button>
                          )}
                        </td>
                      </tr>
                    ))}
                    {(emailData?.logs?.content || []).length === 0 && (
                      <tr><td colSpan={7} className="p-6 text-center text-slate-500">No email notifications recorded yet.</td></tr>
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          )}
          <Pagination page={emailPage} totalPages={emailData?.logs?.totalPages ?? 0} onPageChange={setEmailPage} />
        </div>
      )}
    </div>
  );
};
