import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Archive, Mail, RefreshCw, Search, UserCheck } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { ContactAssignee, ContactMessage, Page } from '../types';
import { toast } from '../store/useToastStore';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { formatDateTime, humanize } from '../lib/format';

const STATUSES: ContactMessage['status'][] = ['NEW', 'IN_PROGRESS', 'RESOLVED'];
const CATEGORIES = ['GENERAL', 'ORDER', 'PARTNERSHIP', 'SUPPORT'];

export const MessagesPage: React.FC = () => {
  const [status, setStatus] = useState('');
  const [category, setCategory] = useState('');
  const [archived, setArchived] = useState<'false' | 'true' | ''>('false');
  const [query, setQuery] = useState('');
  const [searchDraft, setSearchDraft] = useState('');
  const [page, setPage] = useState(0);
  const [resendingId, setResendingId] = useState<number | null>(null);

  const { data: assignees } = useQuery<ContactAssignee[]>({
    queryKey: ['admin-contact-assignees'],
    queryFn: async () => (await adminApi.get('/admin/contact-messages/assignees')).data.data,
  });

  const { data, isLoading, refetch } = useQuery<Page<ContactMessage>>({
    queryKey: ['admin-messages', status, category, archived, query, page],
    queryFn: async () =>
      (await adminApi.get('/admin/contact-messages', {
        params: {
          status: status || undefined,
          category: category || undefined,
          archived: archived === '' ? undefined : archived === 'true',
          query: query || undefined,
          page,
          size: 20,
        },
      })).data.data,
  });

  const updateMsg = async (
    id: number,
    patch: { status?: string; category?: string; archived?: boolean; assignedToUserId?: number }
  ) => {
    try {
      await adminApi.put(`/admin/contact-messages/${id}`, patch);
      toast.success('Contact submission updated');
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const resendNotification = async (id: number) => {
    setResendingId(id);
    try {
      await adminApi.post(`/admin/contact-messages/${id}/resend-notification`);
      toast.success('Email notification queued for delivery');
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setResendingId(null);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Customer Contact Submissions</h1>
        <p className="text-xs text-slate-400 mt-1">
          Triage, assign, resolve, and track automated Admin &amp; Super Admin email notifications for public enquiries.
        </p>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-5 gap-3 text-xs">
        <form onSubmit={(e) => { e.preventDefault(); setQuery(searchDraft.trim()); setPage(0); }} className="relative md:col-span-2">
          <input value={searchDraft} onChange={(e) => setSearchDraft(e.target.value)} placeholder="Search sender, email, subject…" className="admin-input pl-8" />
          <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-3" />
        </form>
        <select value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }} className="admin-input">
          <option value="">All statuses</option>
          {STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
        </select>
        <select value={category} onChange={(e) => { setCategory(e.target.value); setPage(0); }} className="admin-input">
          <option value="">All categories</option>
          {CATEGORIES.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}
        </select>
        <select value={archived} onChange={(e) => { setArchived(e.target.value as 'false' | 'true' | ''); setPage(0); }} className="admin-input">
          <option value="false">Active Inbox</option>
          <option value="true">Archived</option>
          <option value="">All Messages</option>
        </select>
      </div>

      {isLoading ? <LoadingSpinner /> : (
        <div className="space-y-3">
          {(data?.content || []).length === 0 && <p className="text-xs text-slate-500">No messages match the current filters.</p>}
          {(data?.content || []).map((m) => {
            const emailStatus = m.emailNotificationStatus || 'PENDING';
            return (
              <div key={m.id} className="admin-card p-5 text-xs space-y-3">
                <div className="flex flex-col xl:flex-row xl:items-center justify-between gap-3">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-[11px] text-amber-400 font-bold">#{m.id}</span>
                      <p className="font-bold text-white text-sm">{m.subject}</p>
                      <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold inline-flex items-center gap-1 ${
                        emailStatus === 'SENT' ? 'bg-emerald-500/20 text-emerald-300'
                          : emailStatus === 'FAILED' ? 'bg-rose-500/20 text-rose-300'
                            : emailStatus === 'PARTIAL' ? 'bg-amber-500/20 text-amber-300'
                              : 'bg-sky-500/20 text-sky-300'
                      }`} title={m.notificationError || undefined}>
                        <Mail className="w-3 h-3" /> Email: {emailStatus}
                      </span>
                    </div>
                    <p className="text-slate-400 mt-0.5">
                      {m.name} · <a href={`mailto:${m.email}`} className="text-amber-400 underline">{m.email}</a>
                      {m.phone ? ` · ${m.phone}` : ''} · Submitted: {formatDateTime(m.createdAt)}
                      {m.lastNotifiedAt ? ` · Notified: ${formatDateTime(m.lastNotifiedAt)}` : ''}
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <div className="flex items-center gap-1">
                      <UserCheck className="w-3.5 h-3.5 text-slate-400" />
                      <select
                        aria-label={`Assign message #${m.id}`}
                        value={m.assignedToUserId ?? 0}
                        onChange={(e) => updateMsg(m.id, { assignedToUserId: Number(e.target.value) })}
                        className="admin-input w-44 py-1.5"
                      >
                        <option value={0}>Unassigned (Default Admin)</option>
                        {(assignees || []).map((a) => (
                          <option key={a.id} value={a.id}>{a.name} ({a.role})</option>
                        ))}
                      </select>
                    </div>
                    <select value={m.category || 'GENERAL'} onChange={(e) => updateMsg(m.id, { category: e.target.value })} className="admin-input w-28 py-1.5">
                      {CATEGORIES.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}
                    </select>
                    <select value={m.status} onChange={(e) => updateMsg(m.id, { status: e.target.value })} className="admin-input w-32 py-1.5">
                      {STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                    </select>
                    <button
                      onClick={() => resendNotification(m.id)}
                      disabled={resendingId === m.id}
                      className="admin-btn-secondary py-1.5 px-3 flex items-center gap-1"
                      title="Resend notification emails to Admin & Super Admin"
                    >
                      <RefreshCw className={`w-3.5 h-3.5 ${resendingId === m.id ? 'animate-spin' : ''}`} /> Notify
                    </button>
                    <button
                      onClick={() => updateMsg(m.id, { archived: !m.archived })}
                      className="admin-btn-secondary py-1.5 px-3 flex items-center gap-1"
                    >
                      <Archive className="w-3.5 h-3.5" /> {m.archived ? 'Unarchive' : 'Archive'}
                    </button>
                  </div>
                </div>
                <p className="text-slate-300 whitespace-pre-line bg-slate-950/50 border border-slate-800/80 rounded-xl p-3">{m.message}</p>
                {m.notificationError && (
                  <p className="text-[11px] text-rose-300">Notification error: {m.notificationError}</p>
                )}
              </div>
            );
          })}
        </div>
      )}
      <Pagination page={page} totalPages={data?.totalPages ?? 0} onPageChange={setPage} />
    </div>
  );
};
