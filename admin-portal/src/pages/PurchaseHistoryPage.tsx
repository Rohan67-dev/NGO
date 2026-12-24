import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Search, FileSpreadsheet } from 'lucide-react';
import { adminApi } from '../api/adminApi';
import { Page, PurchaseExcelRecord } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { formatDateTime, formatINR } from '../lib/format';

export const PurchaseHistoryPage: React.FC = () => {
  const [preset, setPreset] = useState('ALL');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [query, setQuery] = useState('');
  const [searchDraft, setSearchDraft] = useState('');
  const [paymentStatus, setPaymentStatus] = useState('');
  const [orderStatus, setOrderStatus] = useState('');
  const [page, setPage] = useState(0);

  const { data, isLoading } = useQuery<Page<PurchaseExcelRecord>>({
    queryKey: ['purchase-history', preset, fromDate, toDate, query, paymentStatus, orderStatus, page],
    queryFn: async () =>
      (await adminApi.get('/admin/purchases/excel/records', {
        params: {
          preset,
          from: preset === 'CUSTOM' && fromDate ? fromDate : undefined,
          to: preset === 'CUSTOM' && toDate ? toDate : undefined,
          query: query || undefined,
          paymentStatus: paymentStatus || undefined,
          orderStatus: orderStatus || undefined,
          page,
          size: 30,
        },
      })).data.data,
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white">Purchase History</h1>
          <p className="text-xs text-slate-400 mt-1">Complete itemized purchase ledger across successful, pending, failed, cancelled, and refunded orders.</p>
        </div>
        <Link to="/purchase-excel" className="admin-btn-secondary flex items-center gap-1.5 self-start">
          <FileSpreadsheet className="w-3.5 h-3.5 text-emerald-400" /> Purchase Excel Report
        </Link>
      </div>

      <div className="admin-card p-4 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 text-xs">
        <form onSubmit={(e) => { e.preventDefault(); setQuery(searchDraft.trim()); setPage(0); }} className="relative lg:col-span-2">
          <input value={searchDraft} onChange={(e) => setSearchDraft(e.target.value)} placeholder="Search order #, customer, product…" className="admin-input pl-8" />
          <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-3" />
        </form>
        <select value={preset} onChange={(e) => { setPreset(e.target.value); setPage(0); }} className="admin-input">
          <option value="ALL">All Time</option>
          <option value="TODAY">Today</option>
          <option value="YESTERDAY">Yesterday</option>
          <option value="LAST_7_DAYS">Last 7 Days</option>
          <option value="LAST_30_DAYS">Last 30 Days</option>
          <option value="THIS_MONTH">This Month</option>
          <option value="CUSTOM">Custom Range</option>
        </select>
        <select value={paymentStatus} onChange={(e) => { setPaymentStatus(e.target.value); setPage(0); }} className="admin-input">
          <option value="">All Payment Status</option>
          <option value="PAID">Paid</option>
          <option value="PENDING">Pending</option>
          <option value="FAILED">Failed</option>
          <option value="REFUNDED">Refunded</option>
        </select>
        <select value={orderStatus} onChange={(e) => { setOrderStatus(e.target.value); setPage(0); }} className="admin-input">
          <option value="">All Order Status</option>
          <option value="PENDING">Pending</option>
          <option value="CONFIRMED">Confirmed</option>
          <option value="SHIPPED">Shipped</option>
          <option value="DELIVERED">Delivered</option>
          <option value="CANCELLED">Cancelled</option>
          <option value="REFUNDED">Refunded</option>
        </select>
        {preset === 'CUSTOM' && (
          <>
            <input type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} className="admin-input" />
            <input type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} className="admin-input" />
          </>
        )}
      </div>

      {isLoading ? <LoadingSpinner /> : (
        <div className="admin-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs text-slate-300">
              <thead className="bg-slate-950/80 text-[10px] uppercase text-slate-500">
                <tr>
                  <th className="p-3">Order ID</th>
                  <th className="p-3">Date</th>
                  <th className="p-3">Customer</th>
                  <th className="p-3">Product</th>
                  <th className="p-3">Qty</th>
                  <th className="p-3">Line Total</th>
                  <th className="p-3">Payment</th>
                  <th className="p-3">Order Status</th>
                  <th className="p-3">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/80">
                {(data?.content || []).map((r) => (
                  <tr key={r.id} className="hover:bg-slate-900/50">
                    <td className="p-3 font-mono text-amber-300 whitespace-nowrap">{r.orderNumber}</td>
                    <td className="p-3 whitespace-nowrap">{formatDateTime(r.orderDate)}</td>
                    <td className="p-3">
                      <p className="font-semibold text-white">{r.customerName}</p>
                      <p className="text-[11px] text-slate-400">{r.customerEmail}</p>
                    </td>
                    <td className="p-3">{r.productName}</td>
                    <td className="p-3 font-bold">{r.quantity}</td>
                    <td className="p-3 font-bold text-white">{formatINR(r.lineTotal)}</td>
                    <td className="p-3 whitespace-nowrap">{r.paymentStatus}</td>
                    <td className="p-3 whitespace-nowrap">{r.orderStatus}</td>
                    <td className="p-3 whitespace-nowrap">
                      <Link to={`/orders?query=${encodeURIComponent(r.orderNumber)}`} className="text-amber-400 hover:underline font-semibold">
                        View Order
                      </Link>
                    </td>
                  </tr>
                ))}
                {(data?.content || []).length === 0 && (
                  <tr><td colSpan={9} className="p-6 text-center text-slate-500">No purchase history rows found.</td></tr>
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
