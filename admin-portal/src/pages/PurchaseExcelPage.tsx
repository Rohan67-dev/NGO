import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  CheckCircle2, Download, ExternalLink, FileSpreadsheet, RefreshCw, Search, AlertTriangle, Clock
} from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { Page, PurchaseExcelRecord, PurchaseExcelStatus } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { toast } from '../store/useToastStore';
import { formatDateTime, formatINR } from '../lib/format';

export const PurchaseExcelPage: React.FC = () => {
  const [query, setQuery] = useState('');
  const [searchDraft, setSearchDraft] = useState('');
  const [paymentStatus, setPaymentStatus] = useState('');
  const [orderStatus, setOrderStatus] = useState('');
  const [page, setPage] = useState(0);
  const [syncing, setSyncing] = useState(false);
  const [downloading, setDownloading] = useState(false);

  const { data: statusData, refetch: refetchStatus } = useQuery<PurchaseExcelStatus>({
    queryKey: ['purchase-excel-status'],
    queryFn: async () => (await adminApi.get('/admin/purchases/excel/status')).data.data,
    refetchInterval: 30_000,
  });

  const { data: recordsPage, isLoading, refetch: refetchRecords } = useQuery<Page<PurchaseExcelRecord>>({
    queryKey: ['purchase-excel-records', query, paymentStatus, orderStatus, page],
    queryFn: async () =>
      (await adminApi.get('/admin/purchases/excel/records', {
        params: {
          query: query || undefined,
          paymentStatus: paymentStatus || undefined,
          orderStatus: orderStatus || undefined,
          page,
          size: 50,
        },
      })).data.data,
  });

  const handleSyncNow = async () => {
    setSyncing(true);
    try {
      await adminApi.post('/admin/purchases/excel/sync');
      toast.success('Purchase Excel workbook synchronized');
      refetchStatus();
      refetchRecords();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSyncing(false);
    }
  };

  const handleDownloadSnapshot = async () => {
    setDownloading(true);
    try {
      const res = await adminApi.get('/admin/purchases/excel/workbook.xlsx', {
        params: {
          query: query || undefined,
          paymentStatus: paymentStatus || undefined,
          orderStatus: orderStatus || undefined,
        },
        responseType: 'blob',
      });
      const url = URL.createObjectURL(res.data as Blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'purchase-workbook.xlsx';
      a.click();
      URL.revokeObjectURL(url);
      toast.success('Downloaded Excel (.xlsx) workbook copy');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white flex items-center gap-2">
            <FileSpreadsheet className="w-6 h-6 text-emerald-400" />
            Purchase Excel Report
          </h1>
          <p className="text-xs text-slate-400 mt-1">
            Live synchronized purchase workbook — updated automatically on every order, payment verification, cancellation, and refund.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          {statusData?.workbookWebUrl && (
            <a
              href={statusData.workbookWebUrl}
              target="_blank"
              rel="noreferrer"
              className="admin-btn-primary flex items-center gap-1.5"
            >
              <ExternalLink className="w-3.5 h-3.5" /> Open in Excel Online
            </a>
          )}
          <button onClick={handleSyncNow} disabled={syncing} className="admin-btn-secondary flex items-center gap-1.5">
            <RefreshCw className={`w-3.5 h-3.5 ${syncing ? 'animate-spin' : ''}`} />
            {syncing ? 'Syncing…' : 'Sync / Retry Now'}
          </button>
          <button onClick={handleDownloadSnapshot} disabled={downloading} className="admin-btn-secondary flex items-center gap-1.5">
            <Download className="w-3.5 h-3.5" /> Download .xlsx Copy
          </button>
        </div>
      </div>

      {/* Sync Status Banner */}
      {statusData && (
        <div className="admin-card p-5 grid grid-cols-1 md:grid-cols-4 gap-4 text-xs">
          <div className="space-y-1">
            <span className="text-[10px] uppercase tracking-wider text-slate-500 font-bold">Sync Status</span>
            <div className="flex items-center gap-2 font-bold text-white">
              {statusData.overallStatus === 'UP_TO_DATE' ? (
                <CheckCircle2 className="w-4 h-4 text-emerald-400" />
              ) : statusData.overallStatus === 'ATTENTION_NEEDED' ? (
                <AlertTriangle className="w-4 h-4 text-rose-400" />
              ) : (
                <Clock className="w-4 h-4 text-amber-400" />
              )}
              <span>{statusData.overallStatus}</span>
            </div>
            <p className="text-[11px] text-slate-400">
              {statusData.graphConfigured ? 'Microsoft Excel Online (Graph API)' : 'Centralized PostgreSQL Live Workbook'}
            </p>
          </div>
          <div className="space-y-1">
            <span className="text-[10px] uppercase tracking-wider text-slate-500 font-bold">Last Successful Excel Update</span>
            <p className="font-bold text-white">
              {statusData.lastSuccessfulSyncAt ? formatDateTime(statusData.lastSuccessfulSyncAt) : 'Pending initial sync'}
            </p>
          </div>
          <div className="space-y-1">
            <span className="text-[10px] uppercase tracking-wider text-slate-500 font-bold">Workbook Coverage</span>
            <p className="font-bold text-white">{statusData.totalRows} line row(s) &bull; {statusData.syncedOrders} order(s) synced</p>
          </div>
          <div className="space-y-1">
            <span className="text-[10px] uppercase tracking-wider text-slate-500 font-bold">Retry Queue</span>
            <p className="font-bold text-white">
              {statusData.pendingOrders} pending &bull; <span className={statusData.failedOrders > 0 ? 'text-rose-400' : ''}>{statusData.failedOrders} failed</span>
            </p>
          </div>
        </div>
      )}

      {/* Spreadsheet Filters */}
      <div className="admin-card p-4 grid grid-cols-1 md:grid-cols-4 gap-3 text-xs">
        <form onSubmit={(e) => { e.preventDefault(); setQuery(searchDraft.trim()); setPage(0); }} className="relative md:col-span-2">
          <input
            value={searchDraft}
            onChange={(e) => setSearchDraft(e.target.value)}
            placeholder="Filter by Order ID, Customer, Email, or Product…"
            className="admin-input pl-8"
          />
          <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-3" />
        </form>
        <select value={paymentStatus} onChange={(e) => { setPaymentStatus(e.target.value); setPage(0); }} className="admin-input">
          <option value="">All Payment Statuses</option>
          <option value="PAID">Paid</option>
          <option value="PENDING">Pending</option>
          <option value="FAILED">Failed</option>
          <option value="REFUNDED">Refunded</option>
        </select>
        <select value={orderStatus} onChange={(e) => { setOrderStatus(e.target.value); setPage(0); }} className="admin-input">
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

      {/* Live Web Spreadsheet Grid */}
      {isLoading ? <LoadingSpinner label="Loading live workbook…" /> : (
        <div className="admin-card overflow-hidden border border-emerald-500/20">
          <div className="px-4 py-2.5 bg-emerald-950/30 border-b border-slate-800 flex items-center justify-between text-[11px] text-emerald-300 font-semibold">
            <span>Sheet: Purchases (Live Web Spreadsheet View)</span>
            <span>{recordsPage?.totalElements ?? 0} total rows</span>
          </div>
          <div className="overflow-x-auto max-h-[65vh]">
            <table className="w-full text-left text-xs text-slate-200 border-collapse">
              <thead className="bg-slate-950 text-[10px] uppercase text-slate-400 sticky top-0 z-10">
                <tr>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Order ID</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Customer Name</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Email</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Contact</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Product Name</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Product ID</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Qty</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Unit Price</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Total Amount</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Payment Status</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Method</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Transaction ID</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Order Date</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Delivery Address</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Order Status</th>
                  <th className="p-2.5 border border-slate-800 whitespace-nowrap">Sync</th>
                </tr>
              </thead>
              <tbody>
                {(recordsPage?.content || []).map((r) => (
                  <tr key={r.id} className="hover:bg-slate-900/70">
                    <td className="p-2.5 border border-slate-800/80 font-mono text-amber-300 whitespace-nowrap">{r.orderNumber}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap">{r.customerName}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap text-slate-400">{r.customerEmail}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap">{r.customerPhone || '—'}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap font-medium">{r.productName}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap text-center">{r.productId}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap text-center font-bold">{r.quantity}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap">{formatINR(r.unitPrice)}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap font-bold">{formatINR(r.orderTotal)}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap">
                      <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                        r.paymentStatus === 'PAID' ? 'bg-emerald-500/20 text-emerald-300'
                          : r.paymentStatus === 'FAILED' ? 'bg-rose-500/20 text-rose-300'
                            : r.paymentStatus === 'REFUNDED' ? 'bg-purple-500/20 text-purple-300'
                              : 'bg-amber-500/20 text-amber-300'
                      }`}>{r.paymentStatus}</span>
                    </td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap">{r.paymentMethod || '—'}</td>
                    <td className="p-2.5 border border-slate-800/80 font-mono text-[11px] whitespace-nowrap">{r.transactionId || '—'}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap">{formatDateTime(r.orderDate)}</td>
                    <td className="p-2.5 border border-slate-800/80 max-w-xs truncate" title={r.deliveryAddress}>{r.deliveryAddress}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap font-semibold">{r.orderStatus}</td>
                    <td className="p-2.5 border border-slate-800/80 whitespace-nowrap text-[10px]">
                      <span className={r.graphSyncStatus === 'FAILED' ? 'text-rose-400 font-bold' : 'text-emerald-400'}>
                        {r.graphSyncStatus}
                      </span>
                    </td>
                  </tr>
                ))}
                {(recordsPage?.content || []).length === 0 && (
                  <tr><td colSpan={16} className="p-8 text-center text-slate-500">No purchase records recorded yet.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
      <Pagination page={page} totalPages={recordsPage?.totalPages ?? 0} onPageChange={setPage} />
    </div>
  );
};
