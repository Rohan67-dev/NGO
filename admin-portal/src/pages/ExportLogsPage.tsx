import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { FileClock, RefreshCw } from 'lucide-react';
import { adminApi } from '../api/adminApi';
import { Page, ReportExportLog } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { formatDateTime } from '../lib/format';
import { useAdminAuthStore } from '../store/useAdminAuthStore';

export const ExportLogsPage: React.FC = () => {
  const [page, setPage] = useState(0);
  const role = useAdminAuthStore((s) => s.user?.role);

  const { data, isLoading, refetch } = useQuery<Page<ReportExportLog>>({
    queryKey: ['admin-export-logs', page],
    queryFn: async () => (await adminApi.get('/admin/purchases/export-logs', { params: { page, size: 25 } })).data.data,
  });

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white flex items-center gap-2">
            <FileClock className="w-6 h-6 text-amber-400" /> Export Activity Logs
          </h1>
          <p className="text-xs text-slate-400 mt-1">
            {role === 'SUPER_ADMIN'
              ? 'Super Admin visibility into all report downloads across every administrator.'
              : 'Your recent report export history.'}
          </p>
        </div>
        <button onClick={() => refetch()} className="admin-btn-secondary flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {isLoading ? <LoadingSpinner /> : (
        <div className="admin-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs text-slate-300">
              <thead className="bg-slate-950/80 text-[10px] uppercase text-slate-500">
                <tr>
                  <th className="p-3">Export ID</th>
                  <th className="p-3">Administrator</th>
                  <th className="p-3">Date &amp; Time</th>
                  <th className="p-3">Report Type</th>
                  <th className="p-3">Date Range &amp; Filters</th>
                  <th className="p-3">Format</th>
                  <th className="p-3">Records</th>
                  <th className="p-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/80">
                {(data?.content || []).map((log) => (
                  <tr key={log.id} className="hover:bg-slate-900/50">
                    <td className="p-3 font-mono text-amber-300 whitespace-nowrap">{log.exportCode}</td>
                    <td className="p-3">
                      <p className="font-semibold text-white">{log.adminName}</p>
                      <p className="text-[11px] text-slate-400">{log.adminEmail}</p>
                    </td>
                    <td className="p-3 whitespace-nowrap">{formatDateTime(log.createdAt)}</td>
                    <td className="p-3 whitespace-nowrap font-medium">{log.reportType}</td>
                    <td className="p-3 text-slate-400">
                      <p>{log.dateRangeLabel || 'ALL'}</p>
                      {log.filterSummary && <p className="text-[10px] text-slate-500">{log.filterSummary}</p>}
                    </td>
                    <td className="p-3 whitespace-nowrap font-bold">{log.exportFormat}</td>
                    <td className="p-3 font-bold">{log.recordCount}</td>
                    <td className="p-3 whitespace-nowrap">
                      <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                        log.status === 'COMPLETED' ? 'bg-emerald-500/20 text-emerald-300' : 'bg-rose-500/20 text-rose-300'
                      }`}>{log.status}</span>
                    </td>
                  </tr>
                ))}
                {(data?.content || []).length === 0 && (
                  <tr><td colSpan={8} className="p-6 text-center text-slate-500">No export activity recorded yet.</td></tr>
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
