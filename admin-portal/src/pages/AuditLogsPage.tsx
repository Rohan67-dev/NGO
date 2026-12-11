import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Search } from 'lucide-react';
import { adminApi } from '../api/adminApi';
import { AuditLog, Page } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { formatDateTime, humanize } from '../lib/format';

export const AuditLogsPage: React.FC = () => {
  const [action, setAction] = useState('');
  const [actor, setActor] = useState('');
  const [result, setResult] = useState('');
  const [page, setPage] = useState(0);

  const { data, isLoading } = useQuery<Page<AuditLog>>({
    queryKey: ['admin-audit-logs', action, actor, result, page],
    queryFn: async () =>
      (await adminApi.get('/admin/audit-logs', {
        params: {
          action: action.trim() || undefined,
          actor: actor.trim() || undefined,
          result: result || undefined,
          page,
          size: 30,
        },
      })).data.data,
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Immutable Audit Logs</h1>
        <p className="text-xs text-slate-400 mt-1">Super Admin security trail of logins, role changes, order updates, inventory edits, and exports.</p>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-3 text-xs">
        <div className="relative">
          <input value={action} onChange={(e) => { setAction(e.target.value); setPage(0); }} placeholder="Filter by action (e.g. LOGIN, ORDER)…" className="admin-input pl-8" />
          <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-3" />
        </div>
        <input value={actor} onChange={(e) => { setActor(e.target.value); setPage(0); }} placeholder="Filter by actor email…" className="admin-input" />
        <select value={result} onChange={(e) => { setResult(e.target.value); setPage(0); }} className="admin-input">
          <option value="">All outcomes</option>
          <option value="SUCCESS">Success</option>
          <option value="FAILURE">Failure</option>
          <option value="DENIED">Denied</option>
        </select>
      </div>

      {isLoading ? <LoadingSpinner /> : (
        <div className="admin-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs text-slate-300">
              <thead className="bg-slate-950/70 text-[10px] uppercase text-slate-500">
                <tr>
                  <th className="p-3">Timestamp</th>
                  <th className="p-3">Actor</th>
                  <th className="p-3">Action</th>
                  <th className="p-3">Entity</th>
                  <th className="p-3">Details</th>
                  <th className="p-3">Result</th>
                  <th className="p-3">IP</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/80">
                {(data?.content || []).map((log) => (
                  <tr key={log.id}>
                    <td className="p-3 whitespace-nowrap text-[11px]">{formatDateTime(log.createdAt)}</td>
                    <td className="p-3">
                      <p className="text-white font-semibold">{log.actorEmail}</p>
                      <p className="text-[10px] text-slate-500">{log.actorRole}</p>
                    </td>
                    <td className="p-3 font-mono text-[11px] text-amber-300">{humanize(log.action)}</td>
                    <td className="p-3 text-[11px]">{log.entityType}{log.entityId ? ` #${log.entityId}` : ''}</td>
                    <td className="p-3 max-w-xs truncate" title={log.details}>{log.details || '—'}</td>
                    <td className="p-3">
                      <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                        log.result === 'SUCCESS' ? 'bg-emerald-950 text-emerald-300' :
                        log.result === 'DENIED' ? 'bg-amber-950 text-amber-300' : 'bg-rose-950 text-rose-300'
                      }`}>{log.result}</span>
                    </td>
                    <td className="p-3 font-mono text-[11px]">{log.ipAddress || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
      <Pagination page={page} totalPages={data?.totalPages ?? 0} onPageChange={setPage} />
    </div>
  );
};
