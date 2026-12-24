import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  CheckCircle2, Clock, Download, FileSpreadsheet, FileText, RefreshCw, ShoppingBag,
  AlertTriangle, XCircle, RotateCcw, ExternalLink
} from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { Product, PurchaseDashboardResponse, PurchaseExcelStatus } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { toast } from '../store/useToastStore';
import { formatDateTime, formatINR } from '../lib/format';

const PRESETS = [
  { value: 'ALL', label: 'All Time' },
  { value: 'TODAY', label: 'Today' },
  { value: 'YESTERDAY', label: 'Yesterday' },
  { value: 'LAST_7_DAYS', label: 'Last 7 Days' },
  { value: 'LAST_30_DAYS', label: 'Last 30 Days' },
  { value: 'THIS_MONTH', label: 'This Month' },
  { value: 'CUSTOM', label: 'Custom Range' },
];

const GROUP_VIEWS = [
  { value: 'PURCHASES', label: 'Purchase Line Items' },
  { value: 'PRODUCTS', label: 'Product-Wise Purchases' },
  { value: 'CUSTOMERS', label: 'Customer-Wise Purchases' },
  { value: 'PAYMENT_STATUS', label: 'Payment-Status-Wise' },
  { value: 'ORDER_STATUS', label: 'Order-Status-Wise' },
];

export const PurchaseDashboardPage: React.FC = () => {
  const [preset, setPreset] = useState('ALL');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [productId, setProductId] = useState('');
  const [query, setQuery] = useState('');
  const [paymentStatus, setPaymentStatus] = useState('');
  const [orderStatus, setOrderStatus] = useState('');
  const [groupBy, setGroupBy] = useState('PURCHASES');
  const [exporting, setExporting] = useState<string | null>(null);

  const { data: productsData } = useQuery<{ content: Product[] }>({
    queryKey: ['purchase-dash-products'],
    queryFn: async () => (await adminApi.get('/admin/products', { params: { size: 200 } })).data.data,
  });

  const { data: excelStatus } = useQuery<PurchaseExcelStatus>({
    queryKey: ['purchase-excel-status'],
    queryFn: async () => (await adminApi.get('/admin/purchases/excel/status')).data.data,
  });

  const { data, isLoading, refetch } = useQuery<PurchaseDashboardResponse>({
    queryKey: ['purchase-dashboard', preset, fromDate, toDate, productId, query, paymentStatus, orderStatus, groupBy],
    queryFn: async () =>
      (await adminApi.get('/admin/purchases/dashboard', {
        params: {
          preset,
          from: preset === 'CUSTOM' && fromDate ? fromDate : undefined,
          to: preset === 'CUSTOM' && toDate ? toDate : undefined,
          productId: productId || undefined,
          query: query.trim() || undefined,
          paymentStatus: paymentStatus || undefined,
          orderStatus: orderStatus || undefined,
          groupBy,
        },
      })).data.data,
  });

  const exportReport = async (format: 'xlsx' | 'csv' | 'pdf') => {
    setExporting(format);
    try {
      const res = await adminApi.get('/admin/purchases/reports/export', {
        params: {
          format,
          preset,
          from: preset === 'CUSTOM' && fromDate ? fromDate : undefined,
          to: preset === 'CUSTOM' && toDate ? toDate : undefined,
          productId: productId || undefined,
          query: query.trim() || undefined,
          paymentStatus: paymentStatus || undefined,
          orderStatus: orderStatus || undefined,
          groupBy,
        },
        responseType: 'blob',
      });
      const url = URL.createObjectURL(res.data as Blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `purchase-report-${groupBy.toLowerCase()}.${format}`;
      a.click();
      URL.revokeObjectURL(url);
      toast.success(`Exported purchase report (${format.toUpperCase()})`);
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setExporting(null);
    }
  };

  const s = data?.summary;

  return (
    <div className="space-y-6">
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white">Purchase Dashboard &amp; Reporting</h1>
          <p className="text-xs text-slate-400 mt-1">
            Real-time purchase metrics, payment integrity breakdowns, and live Excel workbook synchronization.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {excelStatus?.workbookWebUrl ? (
            <a
              href={excelStatus.workbookWebUrl}
              target="_blank"
              rel="noreferrer"
              className="admin-btn-primary flex items-center gap-1.5"
            >
              <ExternalLink className="w-3.5 h-3.5" /> Purchase Excel Report
            </a>
          ) : (
            <Link to="/purchase-excel" className="admin-btn-primary flex items-center gap-1.5">
              <FileSpreadsheet className="w-3.5 h-3.5" /> Purchase Excel Report
            </Link>
          )}
          <button disabled={!!exporting} onClick={() => exportReport('xlsx')} className="admin-btn-secondary flex items-center gap-1.5">
            <FileSpreadsheet className="w-3.5 h-3.5 text-emerald-400" /> Export .xlsx
          </button>
          <button disabled={!!exporting} onClick={() => exportReport('csv')} className="admin-btn-secondary flex items-center gap-1.5">
            <Download className="w-3.5 h-3.5" /> Export CSV
          </button>
          <button disabled={!!exporting} onClick={() => exportReport('pdf')} className="admin-btn-secondary flex items-center gap-1.5">
            <FileText className="w-3.5 h-3.5 text-amber-400" /> Export PDF
          </button>
        </div>
      </div>

      {/* Filters */}
      <div className="admin-card p-5 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 text-xs">
        <div>
          <label className="admin-label">Date Range</label>
          <select value={preset} onChange={(e) => setPreset(e.target.value)} className="admin-input">
            {PRESETS.map((p) => <option key={p.value} value={p.value}>{p.label}</option>)}
          </select>
        </div>
        {preset === 'CUSTOM' && (
          <>
            <div>
              <label className="admin-label">From Date</label>
              <input type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} className="admin-input" />
            </div>
            <div>
              <label className="admin-label">To Date</label>
              <input type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} className="admin-input" />
            </div>
          </>
        )}
        <div>
          <label className="admin-label">Product</label>
          <select value={productId} onChange={(e) => setProductId(e.target.value)} className="admin-input">
            <option value="">All Products</option>
            {(productsData?.content || []).map((p) => (
              <option key={p.id} value={p.id}>{p.name}</option>
            ))}
          </select>
        </div>
        <div>
          <label className="admin-label">Customer / Order Search</label>
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Name, email, order #..."
            className="admin-input"
          />
        </div>
        <div>
          <label className="admin-label">Payment Status</label>
          <select value={paymentStatus} onChange={(e) => setPaymentStatus(e.target.value)} className="admin-input">
            <option value="">All Payment Statuses</option>
            <option value="PAID">Paid</option>
            <option value="PENDING">Pending</option>
            <option value="FAILED">Failed</option>
            <option value="REFUNDED">Refunded</option>
          </select>
        </div>
        <div>
          <label className="admin-label">Order Status</label>
          <select value={orderStatus} onChange={(e) => setOrderStatus(e.target.value)} className="admin-input">
            <option value="">All Order Statuses</option>
            <option value="PENDING">Pending</option>
            <option value="CONFIRMED">Confirmed</option>
            <option value="PROCESSING">Processing</option>
            <option value="PACKED">Packed</option>
            <option value="SHIPPED">Shipped</option>
            <option value="DELIVERED">Delivered</option>
            <option value="CANCELLED">Cancelled</option>
            <option value="REFUNDED">Refunded</option>
          </select>
        </div>
        <div>
          <label className="admin-label">Report Breakdown View</label>
          <select value={groupBy} onChange={(e) => setGroupBy(e.target.value)} className="admin-input">
            {GROUP_VIEWS.map((g) => <option key={g.value} value={g.value}>{g.label}</option>)}
          </select>
        </div>
        <div className="flex items-end">
          <button onClick={() => refetch()} className="admin-btn-secondary w-full flex items-center justify-center gap-1.5">
            <RefreshCw className="w-3.5 h-3.5" /> Refresh
          </button>
        </div>
      </div>

      {/* KPI Cards */}
      {isLoading ? <LoadingSpinner label="Computing purchase metrics…" /> : s && (
        <>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
            <KpiCard label="Total Purchases" value={String(s.totalPurchases)} icon={<ShoppingBag className="w-4 h-4 text-sky-400" />} />
            <KpiCard label="Total Revenue" value={formatINR(s.totalPurchaseRevenue)} icon={<CheckCircle2 className="w-4 h-4 text-emerald-400" />} highlight />
            <KpiCard label="Successful Purchases" value={String(s.successfulPurchases)} icon={<CheckCircle2 className="w-4 h-4 text-emerald-400" />} />
            <KpiCard label="Total Products Sold" value={String(s.totalProductsSold)} icon={<ShoppingBag className="w-4 h-4 text-amber-400" />} />
            <KpiCard label="Pending Payments" value={String(s.pendingPayments)} icon={<Clock className="w-4 h-4 text-amber-400" />} />
            <KpiCard label="Failed Purchases" value={String(s.failedPurchases)} icon={<AlertTriangle className="w-4 h-4 text-rose-400" />} />
            <KpiCard label="Cancelled Orders" value={String(s.cancelledOrders)} icon={<XCircle className="w-4 h-4 text-slate-400" />} />
            <KpiCard label="Refunded Orders" value={String(s.refundedOrders)} icon={<RotateCcw className="w-4 h-4 text-purple-400" />} />
          </div>

          {excelStatus && (
            <div className="admin-card p-4 flex flex-wrap items-center justify-between gap-3 text-xs">
              <div className="flex items-center gap-3">
                <FileSpreadsheet className="w-5 h-5 text-emerald-400" />
                <div>
                  <p className="font-bold text-white">
                    Excel Sync Status: <span className="text-amber-300">{excelStatus.overallStatus}</span> ({excelStatus.syncMode})
                  </p>
                  <p className="text-slate-400">
                    Last successful update: {excelStatus.lastSuccessfulSyncAt ? formatDateTime(excelStatus.lastSuccessfulSyncAt) : 'Not yet synced'} &bull; {excelStatus.totalRows} workbook row(s)
                  </p>
                </div>
              </div>
              <Link to="/purchase-excel" className="text-amber-400 font-semibold hover:underline">
                Open Live Purchase Excel Sheet &rarr;
              </Link>
            </div>
          )}

          {/* Filtered Report Preview Table */}
          {data?.table && (
            <div className="admin-card overflow-hidden">
              <div className="p-4 border-b border-slate-800 flex items-center justify-between text-xs">
                <h2 className="font-bold text-white">{data.table.title}</h2>
                <span className="text-slate-400">{data.table.rows.length} row(s)</span>
              </div>
              <div className="overflow-x-auto max-h-[55vh]">
                <table className="w-full text-left text-xs text-slate-300">
                  <thead className="bg-slate-950/80 text-[10px] uppercase text-slate-500 sticky top-0">
                    <tr>
                      {data.table.headers.map((h) => <th key={h} className="p-3 whitespace-nowrap">{h}</th>)}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/80">
                    {data.table.rows.slice(0, 150).map((row, i) => (
                      <tr key={i} className="hover:bg-slate-900/60">
                        {row.map((cell, ci) => <td key={ci} className="p-3 whitespace-nowrap max-w-xs truncate">{cell || '—'}</td>)}
                      </tr>
                    ))}
                    {data.table.rows.length === 0 && (
                      <tr><td colSpan={data.table.headers.length} className="p-6 text-center text-slate-500">No purchases match these filters.</td></tr>
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
};

const KpiCard: React.FC<{ label: string; value: string; icon: React.ReactNode; highlight?: boolean }> = ({ label, value, icon, highlight }) => (
  <div className={`admin-card p-4 space-y-1.5 ${highlight ? 'border-emerald-500/40' : ''}`}>
    <div className="flex items-center justify-between">
      <span className="text-[11px] font-semibold text-slate-400 uppercase tracking-wider">{label}</span>
      {icon}
    </div>
    <p className="text-xl font-extrabold text-white">{value}</p>
  </div>
);
