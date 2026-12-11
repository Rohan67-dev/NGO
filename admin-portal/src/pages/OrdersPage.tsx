import React, { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Search, X } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { Order, OrderStatus, Page } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { toast } from '../store/useToastStore';
import { formatDate, formatINR, humanize } from '../lib/format';
import { useAdminAuthStore } from '../store/useAdminAuthStore';

const ORDER_STATUSES: OrderStatus[] = ['PENDING', 'CONFIRMED', 'PROCESSING', 'PACKED', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED', 'REFUNDED'];

export const OrdersPage: React.FC = () => {
  const canDispatch = useAdminAuthStore((s) => s.hasPermission('DISPATCH_MANAGE'));
  const [params, setParams] = useSearchParams();
  const orderStatus = params.get('orderStatus') || '';
  const paymentStatus = params.get('paymentStatus') || '';
  const query = params.get('query') || '';
  const from = params.get('from') || '';
  const to = params.get('to') || '';
  const page = Number(params.get('page') || 0);
  const [searchDraft, setSearchDraft] = useState(query);

  const [selected, setSelected] = useState<Order | null>(null);
  const [newStatus, setNewStatus] = useState('');
  const [trackingNumber, setTrackingNumber] = useState('');
  const [shippingCarrier, setShippingCarrier] = useState('');
  const [saving, setSaving] = useState(false);

  const { data: ordersPage, isLoading, refetch } = useQuery<Page<Order>>({
    queryKey: ['admin-orders', orderStatus, paymentStatus, query, from, to, page],
    queryFn: async () =>
      (await adminApi.get('/admin/orders', {
        params: {
          orderStatus: orderStatus || undefined,
          paymentStatus: paymentStatus || undefined,
          query: query || undefined,
          from: from || undefined,
          to: to || undefined,
          page,
          size: 20,
        },
      })).data.data,
    placeholderData: keepPreviousData,
  });

  const setParam = (key: string, val: string) => {
    const next = new URLSearchParams(params);
    if (val) next.set(key, val);
    else next.delete(key);
    if (key !== 'page') next.delete('page');
    setParams(next);
  };

  const openOrder = (ord: Order) => {
    setSelected(ord);
    setNewStatus('');
    setTrackingNumber(ord.trackingNumber || '');
    setShippingCarrier(ord.shippingCarrier || '');
  };

  const updateStatus = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    if (newStatus === 'CANCELLED' && selected.paymentStatus === 'PAID' &&
      !confirm('This order is paid. Cancelling restores stock, and you must refund the customer in the Razorpay dashboard. Continue?')) {
      return;
    }
    setSaving(true);
    try {
      const res = await adminApi.put(`/admin/orders/${selected.id}/status`, {
        orderStatus: newStatus || selected.orderStatus,
        trackingNumber,
        shippingCarrier,
      });
      toast.success('Order updated');
      setSelected(res.data.data);
      setNewStatus('');
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Order &amp; Fulfillment Management</h1>
        <p className="text-xs text-slate-400 mt-1">Confirmed orders are verified by Razorpay payment. Manage packing, carrier tracking, and cancellations.</p>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-5 gap-3 text-xs">
        <form onSubmit={(e) => { e.preventDefault(); setParam('query', searchDraft.trim()); }} className="relative md:col-span-2">
          <input value={searchDraft} onChange={(e) => setSearchDraft(e.target.value)} placeholder="Order #, customer name or email…" className="admin-input pl-8" />
          <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-3" />
        </form>
        <select value={orderStatus} onChange={(e) => setParam('orderStatus', e.target.value)} className="admin-input">
          <option value="">All order statuses</option>
          {ORDER_STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
        </select>
        <select value={paymentStatus} onChange={(e) => setParam('paymentStatus', e.target.value)} className="admin-input">
          <option value="">All payment statuses</option>
          {['PENDING', 'PAID', 'FAILED', 'REFUNDED'].map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
        </select>
        <div className="flex gap-2">
          <input type="date" value={from} onChange={(e) => setParam('from', e.target.value)} className="admin-input" aria-label="From date" />
          <input type="date" value={to} onChange={(e) => setParam('to', e.target.value)} className="admin-input" aria-label="To date" />
        </div>
      </div>

      {isLoading ? <LoadingSpinner /> : (
        <div className="admin-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs text-slate-300">
              <thead className="bg-slate-950/70 text-[10px] uppercase text-slate-500">
                <tr>
                  <th className="p-3">Order #</th>
                  <th className="p-3">Customer</th>
                  <th className="p-3">Date</th>
                  <th className="p-3">Total</th>
                  <th className="p-3">Payment</th>
                  <th className="p-3">Status</th>
                  <th className="p-3 text-right">Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/80">
                {(ordersPage?.content || []).map((o) => (
                  <tr key={o.id} className="hover:bg-slate-800/40">
                    <td className="p-3 font-semibold text-white">{o.orderNumber}</td>
                    <td className="p-3">
                      <p className="text-white">{o.customerName}</p>
                      <p className="text-[10px] text-slate-400">{o.customerEmail}</p>
                    </td>
                    <td className="p-3">{formatDate(o.createdAt)}</td>
                    <td className="p-3 font-bold text-emerald-400">{formatINR(o.totalAmount)}</td>
                    <td className="p-3">
                      <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                        o.paymentStatus === 'PAID' ? 'bg-emerald-950 text-emerald-300' :
                        o.paymentStatus === 'REFUNDED' ? 'bg-slate-800 text-slate-300' : 'bg-amber-950 text-amber-300'
                      }`}>{humanize(o.paymentStatus)}</span>
                    </td>
                    <td className="p-3">{humanize(o.orderStatus)}</td>
                    <td className="p-3 text-right">
                      <button onClick={() => openOrder(o)} className="admin-btn-secondary py-1.5 px-3">Inspect</button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
      <Pagination page={page} totalPages={ordersPage?.totalPages ?? 0} onPageChange={(n) => setParam('page', String(n))} />

      {selected && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-700 rounded-2xl max-w-xl w-full max-h-[90vh] overflow-y-auto p-6 space-y-4 text-xs">
            <div className="flex justify-between items-start">
              <div>
                <h2 className="text-base font-bold text-white">Order {selected.orderNumber}</h2>
                <p className="text-slate-400">{selected.customerName} · {selected.customerEmail}</p>
              </div>
              <button onClick={() => setSelected(null)} className="text-slate-400 hover:text-white"><X className="w-5 h-5" /></button>
            </div>

            {selected.paymentStatus === 'PAID' && selected.orderStatus === 'CANCELLED' && (
              <div className="p-3 rounded-xl bg-rose-950/60 border border-rose-800 text-rose-200">
                Refund due: Payment was captured, then order was cancelled. Confirm the refund in Razorpay Dashboard before marking as Refunded.
              </div>
            )}

            <div className="p-3 rounded-xl bg-slate-950 border border-slate-800">
              <p className="text-[10px] uppercase text-slate-500 font-bold mb-1">Shipping Address</p>
              <p className="text-slate-200">{selected.shippingAddressSnapshot}</p>
            </div>

            <div className="space-y-1.5">
              <p className="text-[10px] uppercase text-slate-500 font-bold">Items</p>
              {selected.items.map((it) => (
                <div key={it.id} className="flex justify-between p-2 rounded-lg bg-slate-950 border border-slate-800">
                  <span>{it.productName} ({it.productSku}) &times; {it.quantity}</span>
                  <span className="font-bold text-emerald-400">{formatINR(it.totalPrice)}</span>
                </div>
              ))}
              <div className="flex justify-between pt-2 font-bold text-white">
                <span>Total ({humanize(selected.paymentStatus)})</span>
                <span>{formatINR(selected.totalAmount)}</span>
              </div>
            </div>

            {canDispatch && (
              <form onSubmit={updateStatus} className="space-y-3 border-t border-slate-800 pt-4">
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label className="admin-label">Next Status</label>
                    <select value={newStatus} onChange={(e) => setNewStatus(e.target.value)} className="admin-input">
                      <option value="">Keep {humanize(selected.orderStatus)}</option>
                      {selected.allowedNextStatuses.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                    </select>
                  </div>
                  <div>
                    <label className="admin-label">Carrier</label>
                    <input value={shippingCarrier} onChange={(e) => setShippingCarrier(e.target.value)} placeholder="e.g. Delhivery, BlueDart" className="admin-input" />
                  </div>
                </div>
                <div>
                  <label className="admin-label">Tracking Number</label>
                  <input value={trackingNumber} onChange={(e) => setTrackingNumber(e.target.value)} placeholder="Required when shipping" className="admin-input" />
                </div>
                <div className="flex justify-end gap-2">
                  <button type="button" onClick={() => setSelected(null)} className="admin-btn-secondary">Close</button>
                  <button type="submit" disabled={saving} className="admin-btn-primary">{saving ? 'Saving…' : 'Update Order'}</button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
