import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  IndianRupee, ShoppingCart, Users, ShoppingBag, AlertTriangle, Megaphone,
  Sparkles, BookOpen, Inbox, ShieldCheck, Activity
} from 'lucide-react';
import { adminApi } from '../api/adminApi';
import { AdminAnalytics } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { formatDateTime, formatINR, humanize } from '../lib/format';
import { useAdminAuthStore } from '../store/useAdminAuthStore';

export const DashboardPage: React.FC = () => {
  const { hasPermission } = useAdminAuthStore();
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');

  const { data: analytics, isLoading, isError, refetch } = useQuery<AdminAnalytics>({
    queryKey: ['admin-dashboard-analytics', fromDate, toDate],
    queryFn: async () =>
      (await adminApi.get('/admin/analytics', {
        params: { from: fromDate || undefined, to: toDate || undefined },
      })).data.data,
  });

  if (isLoading) return <LoadingSpinner label="Loading executive overview…" />;
  if (isError || !analytics) {
    return (
      <div className="admin-card p-8 text-center space-y-3" role="alert">
        <p className="text-xs text-rose-300">Unable to load dashboard analytics from backend.</p>
        <button onClick={() => refetch()} className="admin-btn-primary">Retry</button>
      </div>
    );
  }

  const maxTrendRev = Math.max(1, ...(analytics.revenueTrend || []).map((t) => Number(t.revenue || 0)));
  const maxTrendOrd = Math.max(1, ...(analytics.revenueTrend || []).map((t) => Number(t.orders || 0)));

  const kpis = [
    { label: 'Total Revenue', value: formatINR(analytics.totalRevenue, 0), sub: `This month: ${formatINR(analytics.monthlyRevenue, 0)}`, icon: IndianRupee, color: 'text-emerald-400' },
    { label: 'Orders', value: String(analytics.totalOrders), sub: `${analytics.paidOrders} paid · ${analytics.pendingPaymentOrders} pending/failed`, icon: ShoppingCart, color: 'text-sky-400' },
    { label: 'Customers & Staff', value: String(analytics.totalCustomers), sub: `${analytics.totalAdministrators} admin/staff accounts`, icon: Users, color: 'text-amber-400' },
    { label: 'Catalog Products', value: `${analytics.activeProducts} / ${analytics.totalProducts}`, sub: `${analytics.lowStockProductsCount} low stock · ${analytics.outOfStockProducts} out`, icon: ShoppingBag, color: 'text-violet-400' },
    { label: 'Campaigns & Impact', value: `${analytics.activeCampaignsCount} / ${analytics.totalCampaigns}`, sub: `${analytics.totalImpactProjects} projects · ${analytics.publishedStoriesCount} stories`, icon: Sparkles, color: 'text-teal-400' },
    { label: 'Contact Enquiries', value: String(analytics.newContactMessages), sub: `${analytics.totalContactMessages} total inbox messages`, icon: Inbox, color: 'text-rose-400' },
  ];

  const orderStatusBreakdown = [
    { key: 'PENDING', label: 'Pending', color: 'bg-slate-500' },
    { key: 'CONFIRMED', label: 'Confirmed', color: 'bg-sky-500' },
    { key: 'PROCESSING', label: 'Processing', color: 'bg-indigo-500' },
    { key: 'PACKED', label: 'Packed', color: 'bg-violet-500' },
    { key: 'SHIPPED', label: 'Shipped', color: 'bg-amber-500' },
    { key: 'DELIVERED', label: 'Delivered', color: 'bg-emerald-500' },
    { key: 'CANCELLED', label: 'Cancelled', color: 'bg-rose-500' },
    { key: 'REFUNDED', label: 'Refunded', color: 'bg-pink-500' },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white">Executive Operations Dashboard</h1>
          <p className="text-xs text-slate-400 mt-1">
            Live database metrics across storefront orders, inventory, campaigns, and NGO impact records.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2 text-xs">
          <div>
            <label htmlFor="dash-from" className="sr-only">From date</label>
            <input id="dash-from" type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} className="admin-input w-36" />
          </div>
          <span className="text-slate-500">to</span>
          <div>
            <label htmlFor="dash-to" className="sr-only">To date</label>
            <input id="dash-to" type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} className="admin-input w-36" />
          </div>
          {(fromDate || toDate) && (
            <button onClick={() => { setFromDate(''); setToDate(''); }} className="admin-btn-secondary py-2 px-3">Reset</button>
          )}
        </div>
      </div>

      {/* Actionable Banners */}
      {(analytics.refundsDueCount > 0 || analytics.lowStockProductsCount > 0 || analytics.newContactMessages > 0) && (
        <div className="grid grid-cols-1 md:grid-cols-3 gap-3 text-xs">
          {analytics.refundsDueCount > 0 && hasPermission('ORDERS_READ') && (
            <Link to="/orders?orderStatus=CANCELLED&paymentStatus=PAID" className="bg-rose-950/60 border border-rose-800 text-rose-200 rounded-xl p-3.5 flex items-center gap-2.5">
              <AlertTriangle className="w-4 h-4 text-rose-400 shrink-0" />
              <span><strong>{analytics.refundsDueCount}</strong> paid cancelled order(s) need Razorpay refund</span>
            </Link>
          )}
          {analytics.lowStockProductsCount > 0 && hasPermission('INVENTORY_MANAGE') && (
            <Link to="/inventory?filter=ALERT" className="bg-amber-950/50 border border-amber-800 text-amber-200 rounded-xl p-3.5 flex items-center gap-2.5">
              <AlertTriangle className="w-4 h-4 text-amber-400 shrink-0" />
              <span><strong>{analytics.lowStockProductsCount}</strong> product(s) below {analytics.lowStockThreshold} units</span>
            </Link>
          )}
          {analytics.newContactMessages > 0 && hasPermission('MESSAGES_MANAGE') && (
            <Link to="/messages?status=NEW" className="bg-sky-950/50 border border-sky-800 text-sky-200 rounded-xl p-3.5 flex items-center gap-2.5">
              <Inbox className="w-4 h-4 text-sky-400 shrink-0" />
              <span><strong>{analytics.newContactMessages}</strong> unread contact enquiry message(s)</span>
            </Link>
          )}
        </div>
      )}

      {/* KPI Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
        {kpis.map((k) => (
          <div key={k.label} className="admin-card p-5 space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-bold uppercase tracking-wider text-slate-400">{k.label}</span>
              <k.icon className={`w-4 h-4 ${k.color}`} />
            </div>
            <p className="text-2xl font-extrabold text-white">{k.value}</p>
            <p className="text-[11px] text-slate-400">{k.sub}</p>
          </div>
        ))}
      </div>

      {/* Charts Row */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="admin-card p-6 lg:col-span-2 space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-sm font-bold text-white">Revenue &amp; Order Trends</h2>
              <p className="text-[11px] text-slate-400">Monthly verified sales revenue and order volume</p>
            </div>
          </div>
          {analytics.revenueTrend?.length === 0 ? (
            <p className="text-xs text-slate-500 py-8 text-center">No trend records in selected period.</p>
          ) : (
            <div className="space-y-4">
              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-6 gap-3 items-end h-44 pt-4 border-b border-slate-800 pb-3">
                {analytics.revenueTrend.map((pt) => {
                  const revPct = Math.round((Number(pt.revenue || 0) / maxTrendRev) * 100);
                  const ordPct = Math.round((Number(pt.orders || 0) / maxTrendOrd) * 100);
                  return (
                    <div key={pt.label} className="flex flex-col items-center h-full justify-end gap-1.5">
                      <div className="w-full flex items-end justify-center gap-1.5 flex-1">
                        <div
                          title={`${pt.label} Revenue: ${formatINR(pt.revenue, 0)}`}
                          style={{ height: `${Math.max(6, revPct)}%` }}
                          className="w-4 rounded-t-md bg-emerald-500/85 transition-all"
                        />
                        <div
                          title={`${pt.label} Orders: ${pt.orders}`}
                          style={{ height: `${Math.max(6, ordPct)}%` }}
                          className="w-4 rounded-t-md bg-amber-500/85 transition-all"
                        />
                      </div>
                      <span className="text-[10px] text-slate-400 text-center leading-tight">{pt.label}</span>
                    </div>
                  );
                })}
              </div>
              <div className="flex items-center gap-5 text-[11px] text-slate-400">
                <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded-sm bg-emerald-500" /> Revenue (INR)</span>
                <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded-sm bg-amber-500" /> Orders Count</span>
              </div>
            </div>
          )}
        </div>

        <div className="admin-card p-6 space-y-4">
          <h2 className="text-sm font-bold text-white">Order Fulfillment Breakdown</h2>
          <div className="space-y-2.5">
            {orderStatusBreakdown.map((st) => {
              const count = analytics.ordersByStatus?.[st.key] ?? 0;
              const pct = analytics.totalOrders > 0 ? Math.round((count / analytics.totalOrders) * 100) : 0;
              return (
                <div key={st.key} className="space-y-1 text-xs">
                  <div className="flex justify-between text-slate-300">
                    <span>{st.label}</span>
                    <span className="font-bold">{count} ({pct}%)</span>
                  </div>
                  <div className="h-1.5 rounded-full bg-slate-800 overflow-hidden">
                    <div className={`h-full ${st.color}`} style={{ width: `${pct}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      </div>

      {/* Product & Campaign Performance + Impact Metrics */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="admin-card p-6 space-y-3">
          <h2 className="text-sm font-bold text-white">Top Performing Products</h2>
          {analytics.topProducts?.length === 0 ? (
            <p className="text-xs text-slate-500">No paid product sales recorded yet.</p>
          ) : (
            <ul className="space-y-2.5 text-xs">
              {analytics.topProducts.map((p) => (
                <li key={p.productId} className="flex items-center justify-between gap-2 pb-2 border-b border-slate-800/80 last:border-0">
                  <div className="min-w-0">
                    <p className="font-semibold text-white truncate">{p.productName}</p>
                    <p className="text-[10px] text-slate-400">{p.sku} · {p.unitsSold} sold</p>
                  </div>
                  <span className="font-bold text-emerald-400 shrink-0">{formatINR(p.revenue, 0)}</span>
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="admin-card p-6 space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-white flex items-center gap-1.5">
              <Megaphone className="w-4 h-4 text-amber-400" /> Campaign Performance
            </h2>
            {hasPermission('CAMPAIGNS_MANAGE') && <Link to="/campaigns" className="text-[11px] text-amber-400 font-semibold">Manage &rarr;</Link>}
          </div>
          {analytics.campaignPerformance?.length === 0 ? (
            <p className="text-xs text-slate-500">No campaigns created yet.</p>
          ) : (
            <div className="space-y-3 text-xs">
              {analytics.campaignPerformance.slice(0, 4).map((c) => (
                <div key={c.id} className="space-y-1">
                  <div className="flex justify-between gap-2">
                    <span className="font-semibold text-white truncate">{c.title}</span>
                    <span className="text-emerald-400 font-bold shrink-0">{Math.round(c.progressPercentage)}%</span>
                  </div>
                  <div className="h-1.5 rounded-full bg-slate-800 overflow-hidden">
                    <div className="h-full bg-emerald-500" style={{ width: `${Math.min(100, c.progressPercentage)}%` }} />
                  </div>
                  <p className="text-[10px] text-slate-400">{formatINR(c.currentAmount, 0)} raised of {formatINR(c.targetAmount, 0)}</p>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="admin-card p-6 space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-white flex items-center gap-1.5">
              <BookOpen className="w-4 h-4 text-teal-400" /> Impact Indicators
            </h2>
            {hasPermission('IMPACT_MANAGE') && <Link to="/impact" className="text-[11px] text-amber-400 font-semibold">Edit &rarr;</Link>}
          </div>
          <div className="grid grid-cols-2 gap-2.5 text-xs">
            {(analytics.impactMetrics || []).slice(0, 4).map((m) => (
              <div key={m.id} className="p-3 rounded-xl bg-slate-950 border border-slate-800">
                <p className="text-lg font-extrabold text-teal-300">{m.value.toLocaleString('en-IN')}</p>
                <p className="font-semibold text-white truncate">{m.title}</p>
                <p className="text-[10px] text-slate-500">{m.unit}</p>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* Recent Orders & Recent Administrative Activity */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="admin-card p-6 space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-white">Recent Orders</h2>
            {hasPermission('ORDERS_READ') && <Link to="/orders" className="text-[11px] text-amber-400 font-semibold">All orders &rarr;</Link>}
          </div>
          {analytics.recentOrders?.length === 0 ? (
            <p className="text-xs text-slate-500">No orders placed yet.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs text-slate-300">
                <thead className="text-[10px] uppercase text-slate-500 border-b border-slate-800">
                  <tr>
                    <th className="py-2 pr-2">Order</th>
                    <th className="py-2 pr-2">Customer</th>
                    <th className="py-2 pr-2">Total</th>
                    <th className="py-2">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {analytics.recentOrders.map((o) => (
                    <tr key={o.id}>
                      <td className="py-2.5 pr-2 font-semibold text-white">{o.orderNumber}</td>
                      <td className="py-2.5 pr-2 truncate max-w-[130px]">{o.customerName}</td>
                      <td className="py-2.5 pr-2 font-bold text-emerald-400">{formatINR(o.totalAmount)}</td>
                      <td className="py-2.5">{humanize(o.orderStatus)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        <div className="admin-card p-6 space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-white flex items-center gap-1.5">
              <Activity className="w-4 h-4 text-amber-400" /> Recent Administrative Activity
            </h2>
            {hasPermission('AUDIT_READ') && <Link to="/audit-logs" className="text-[11px] text-amber-400 font-semibold">Full audit log &rarr;</Link>}
          </div>
          {analytics.recentAuditLogs?.length === 0 ? (
            <p className="text-xs text-slate-500">No administrative actions logged yet.</p>
          ) : (
            <ul className="space-y-2.5 text-xs">
              {analytics.recentAuditLogs.map((log) => (
                <li key={log.id} className="flex items-start justify-between gap-3 pb-2 border-b border-slate-800/70 last:border-0">
                  <div className="min-w-0">
                    <p className="font-semibold text-white flex items-center gap-1.5">
                      <ShieldCheck className="w-3.5 h-3.5 text-amber-400 shrink-0" />
                      <span className="truncate">{humanize(log.action)}</span>
                    </p>
                    <p className="text-[11px] text-slate-400 truncate">{log.details || log.actorEmail}</p>
                  </div>
                  <span className="text-[10px] text-slate-500 shrink-0">{formatDateTime(log.createdAt)}</span>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </div>
  );
};
