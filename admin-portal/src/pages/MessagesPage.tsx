import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Archive, Search } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { ContactMessage, Page } from '../types';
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

  const updateMsg = async (id: number, patch: { status?: string; category?: string; archived?: boolean }) => {
    try {
      await adminApi.put(`/admin/contact-messages/${id}`, patch);
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Contact Enquiries Inbox</h1>
        <p className="text-xs text-slate-400 mt-1">Triage, categorize, resolve, and archive public storefront enquiries.</p>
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
          {(data?.content || []).map((m) => (
            <div key={m.id} className="admin-card p-5 text-xs space-y-2.5">
              <div className="flex flex-col md:flex-row md:items-center justify-between gap-3">
                <div>
                  <p className="font-bold text-white text-sm">{m.subject}</p>
                  <p className="text-slate-400">
                    {m.name} · <a href={`mailto:${m.email}`} className="text-amber-400 underline">{m.email}</a>
                    {m.phone ? ` · ${m.phone}` : ''} · {formatDateTime(m.createdAt)}
                  </p>
                </div>
                <div className="flex flex-wrap gap-2">
                  <select value={m.category || 'GENERAL'} onChange={(e) => updateMsg(m.id, { category: e.target.value })} className="admin-input w-32 py-1.5">
                    {CATEGORIES.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}
                  </select>
                  <select value={m.status} onChange={(e) => updateMsg(m.id, { status: e.target.value })} className="admin-input w-32 py-1.5">
                    {STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                  </select>
                  <button
                    onClick={() => updateMsg(m.id, { archived: !m.archived })}
                    className="admin-btn-secondary py-1.5 px-3 flex items-center gap-1"
                  >
                    <Archive className="w-3.5 h-3.5" /> {m.archived ? 'Unarchive' : 'Archive'}
                  </button>
                </div>
              </div>
              <p className="text-slate-300 whitespace-pre-line">{m.message}</p>
            </div>
          ))}
        </div>
      )}
      <Pagination page={page} totalPages={data?.totalPages ?? 0} onPageChange={setPage} />
    </div>
  );
};
