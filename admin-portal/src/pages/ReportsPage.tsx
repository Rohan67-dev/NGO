import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Download, FileClock, FileSpreadsheet, FileText, PieChart } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { ReportTable } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { toast } from '../store/useToastStore';
import { useAdminAuthStore } from '../store/useAdminAuthStore';

const ALL_REPORTS = [
  { key: 'sales', label: 'Sales Report' },
  { key: 'revenue', label: 'Revenue Report' },
  { key: 'orders', label: 'Orders Report' },
  { key: 'products', label: 'Product Performance' },
  { key: 'inventory', label: 'Inventory Report' },
  { key: 'customers', label: 'Customers Report' },
  { key: 'campaigns', label: 'Campaigns Report' },
  { key: 'impact', label: 'NGO Impact Report' },
  { key: 'payments', label: 'Payments Report' },
];

export const ReportsPage: React.FC = () => {
  const role = useAdminAuthStore((s) => s.user?.role);
  const availableReports = role === 'INVENTORY_MANAGER'
    ? ALL_REPORTS.filter((r) => r.key === 'inventory' || r.key === 'products')
    : ALL_REPORTS;

  const [reportType, setReportType] = useState(availableReports[0]?.key || 'inventory');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [downloading, setDownloading] = useState<string | null>(null);

  const { data: preview, isLoading, isError } = useQuery<ReportTable>({
    queryKey: ['admin-report-preview', reportType, fromDate, toDate],
    queryFn: async () =>
      (await adminApi.get(`/admin/reports/${reportType}/preview`, {
        params: { from: fromDate || undefined, to: toDate || undefined },
      })).data.data,
  });

  const downloadFormat = async (format: 'csv' | 'xlsx' | 'pdf') => {
    setDownloading(format);
    try {
      const res = await adminApi.get(`/admin/reports/${reportType}/export`, {
        params: { format, from: fromDate || undefined, to: toDate || undefined },
        responseType: 'blob',
      });
      const url = URL.createObjectURL(res.data as Blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `${reportType}-report.${format}`;
      a.click();
      URL.revokeObjectURL(url);
      toast.success(`Exported ${reportType}.${format}`);
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDownloading(null);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white">Export Reports</h1>
          <p className="text-xs text-slate-400 mt-1">Generate database-verified reports in CSV, Excel (.xlsx), or PDF. Every export is logged.</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Link to="/purchase-dashboard" className="admin-btn-secondary flex items-center gap-1.5">
            <PieChart className="w-3.5 h-3.5 text-amber-400" /> Purchase Dashboard
          </Link>
          <Link to="/export-logs" className="admin-btn-secondary flex items-center gap-1.5">
            <FileClock className="w-3.5 h-3.5" /> Export Activity Logs
          </Link>
          <button disabled={!!downloading} onClick={() => downloadFormat('csv')} className="admin-btn-secondary flex items-center gap-1.5">
            <Download className="w-3.5 h-3.5" /> CSV
          </button>
          <button disabled={!!downloading} onClick={() => downloadFormat('xlsx')} className="admin-btn-secondary flex items-center gap-1.5">
            <FileSpreadsheet className="w-3.5 h-3.5 text-emerald-400" /> Excel (.xlsx)
          </button>
          <button disabled={!!downloading} onClick={() => downloadFormat('pdf')} className="admin-btn-primary flex items-center gap-1.5">
            <FileText className="w-3.5 h-3.5" /> PDF
          </button>
        </div>
      </div>

      <div className="admin-card p-5 flex flex-col md:flex-row gap-3 text-xs">
        <div className="flex-1">
          <label className="admin-label">Report Dataset</label>
          <select value={reportType} onChange={(e) => setReportType(e.target.value)} className="admin-input">
            {availableReports.map((r) => <option key={r.key} value={r.key}>{r.label}</option>)}
          </select>
        </div>
        <div>
          <label className="admin-label">From Date</label>
          <input type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} className="admin-input" />
        </div>
        <div>
          <label className="admin-label">To Date</label>
          <input type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} className="admin-input" />
        </div>
      </div>

      {isLoading ? <LoadingSpinner label="Generating report preview…" /> : isError ? (
        <div className="admin-card p-6 text-xs text-rose-300">Unable to load report preview.</div>
      ) : preview && (
        <div className="admin-card overflow-hidden">
          <div className="p-4 border-b border-slate-800 flex flex-wrap justify-between items-center gap-2 text-xs">
            <h2 className="font-bold text-white">{preview.title}</h2>
            <span className="text-slate-400">{preview.rows.length} record(s)</span>
          </div>
          <div className="overflow-x-auto max-h-[60vh]">
            <table className="w-full text-left text-xs text-slate-300">
              <thead className="bg-slate-950/80 text-[10px] uppercase text-slate-500 sticky top-0">
                <tr>
                  {preview.headers.map((h) => <th key={h} className="p-3 whitespace-nowrap">{h}</th>)}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/80">
                {preview.rows.slice(0, 100).map((row, idx) => (
                  <tr key={idx}>
                    {row.map((cell, ci) => <td key={ci} className="p-3 whitespace-nowrap">{cell || '—'}</td>)}
                  </tr>
                ))}
                {preview.rows.length === 0 && (
                  <tr><td colSpan={preview.headers.length} className="p-6 text-center text-slate-500">No records in this report window.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
};
