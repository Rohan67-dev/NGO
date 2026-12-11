import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Search } from 'lucide-react';
import { adminApi } from '../api/adminApi';
import { AdminPayment, Page } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { formatDateTime, formatINR, humanize } from '../lib/format';

export const PaymentsPage: React.FC = () => {
  const [query, setQuery] = useState('');
  const [searchDraft, setSearchDraft] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);

  const { data, isLoading } = useQuery<Page<AdminPayment>>({
    queryKey: ['admin-payments', query, status, page],
    queryFn: async () =>
      (await adminApi.get('/admin/payments', {
        params: { query: query || undefined, status: status || undefined, page, size: 20 },
      })).data.data,
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Razorpay Payment Ledger</h1>
        <p className="text-xs text-slate-400 mt-1">Audit payment attempts, captured Razorpay IDs, failures, and refund statuses.</p>
      </div>

      <div className="flex flex-col sm:flex-row gap-3 text-xs">
        <form onSubmit={(e) => { e.preventDefault(); setQuery(searchDraft.trim()); setPage(0); }} className="relative flex-1">
          <input value={searchDraft} onChange={(e) => setSearchDraft(e.target.value)} placeholder="Order #, Razorpay Order/Payment ID, email…" className="admin-input pl-8" />
          <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-3" />
        </form>
        <select value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }} className="admin-input sm:w-44">
          <option value="">All statuses</option>
          <option value="SUCCESS">Success</option>
          <option value="PENDING">Pending</option>
          <option value="FAILED">Failed</option>
          <option value="REFUNDED">Refunded</option>
        </select>
      </div>

      {isLoading ? <LoadingSpinner /> : (
        <div className="admin-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs text-slate-300">
              <thead className="bg-slate-950/70 text-[10px] uppercase text-slate-500">
                <tr>
                  <th className="p-3">Order #</th>
                  <th className="p-3">Customer</th>
                  <th className="p-3">Razorpay Order ID</th>
                  <th className="p-3">Razorpay Payment ID</th>
                  <th className="p-3">Amount</th>
                  <th className="p-3">Payment Status</th>
                  <th className="p-3">Order Status</th>
                  <th className="p-3">Created</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/80">
                {(data?.content || []).map((p) => (
                  <tr key={p.id}>
                    <td className="p-3 font-semibold text-white">{p.orderNumber}</td>
                    <td className="p-3">{p.customerEmail}</td>
                    <td className="p-3 font-mono text-[11px]">{p.razorpayOrderId || '—'}</td>
                    <td className="p-3 font-mono text-[11px]">{p.razorpayPaymentId || '—'}</td>
                    <td className="p-3 font-bold text-emerald-400">{formatINR(p.amount)}</td>
                    <td className="p-3">
                      <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                        p.status === 'SUCCESS' ? 'bg-emerald-950 text-emerald-300' :
                        p.status === 'FAILED' ? 'bg-rose-950 text-rose-300' :
                        p.status === 'REFUNDED' ? 'bg-slate-800 text-slate-300' : 'bg-amber-950 text-amber-300'
                      }`}>{humanize(p.status)}</span>
                    </td>
                    <td className="p-3">{humanize(p.orderStatus)}</td>
                    <td className="p-3 text-[11px]">{formatDateTime(p.createdAt)}</td>
                  </tr>
                ))}
                {(data?.content || []).length === 0 && (
                  <tr><td colSpan={8} className="p-6 text-center text-slate-500">No payment records found.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
      <Pagination page={page} totalPages={data?.totalPages ?? 0} onPageChange={setPage} />
    </div>
  );
};
