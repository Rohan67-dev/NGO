import React, { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Boxes, Download, History, Search, SlidersHorizontal, X } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { InventoryMovement, Page, Product } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { toast } from '../store/useToastStore';
import { formatDateTime, formatINR, humanize } from '../lib/format';

export const InventoryPage: React.FC = () => {
  const [params, setParams] = useSearchParams();
  const filter = params.get('filter') || 'ALL';
  const query = params.get('query') || '';
  const page = Number(params.get('page') || 0);
  const [searchDraft, setSearchDraft] = useState(query);
  const [tab, setTab] = useState<'STOCK' | 'MOVEMENTS'>('STOCK');

  const [adjustProduct, setAdjustProduct] = useState<Product | null>(null);
  const [newStock, setNewStock] = useState('');
  const [reason, setReason] = useState('RESTOCK');
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);

  const { data: summary, refetch: refetchSummary } = useQuery<Record<string, number>>({
    queryKey: ['admin-inventory-summary'],
    queryFn: async () => (await adminApi.get('/admin/inventory/summary')).data.data,
  });

  const { data: invPage, isLoading, refetch } = useQuery<Page<Product>>({
    queryKey: ['admin-inventory', filter, query, page],
    queryFn: async () =>
      (await adminApi.get('/admin/inventory', { params: { filter, query: query || undefined, page, size: 20 } })).data.data,
  });

  const { data: movementsPage, refetch: refetchMovements } = useQuery<Page<InventoryMovement>>({
    queryKey: ['admin-inventory-movements', page],
    queryFn: async () => (await adminApi.get('/admin/inventory/movements', { params: { page, size: 25 } })).data.data,
    enabled: tab === 'MOVEMENTS',
  });

  const setParam = (key: string, val: string) => {
    const next = new URLSearchParams(params);
    if (val) next.set(key, val);
    else next.delete(key);
    if (key !== 'page') next.delete('page');
    setParams(next);
  };

  const submitAdjustment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!adjustProduct) return;
    setSaving(true);
    try {
      await adminApi.post(`/admin/inventory/${adjustProduct.id}/adjust`, {
        newStock: parseInt(newStock, 10),
        reason,
        note,
      });
      toast.success('Stock level updated');
      setAdjustProduct(null);
      setNote('');
      refetch();
      refetchSummary();
      refetchMovements();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const downloadInventoryReport = async () => {
    try {
      const res = await adminApi.get('/admin/reports/inventory/export', { params: { format: 'csv' }, responseType: 'blob' });
      const url = URL.createObjectURL(res.data as Blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'inventory-report.csv';
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white">Inventory Control</h1>
          <p className="text-xs text-slate-400 mt-1">Monitor stock alerts, apply audited stock adjustments, and review movement history.</p>
        </div>
        <div className="flex gap-2">
          <button onClick={() => setTab('STOCK')} className={tab === 'STOCK' ? 'admin-btn-primary' : 'admin-btn-secondary'}>
            <Boxes className="w-3.5 h-3.5 inline mr-1" /> Stock Levels
          </button>
          <button onClick={() => setTab('MOVEMENTS')} className={tab === 'MOVEMENTS' ? 'admin-btn-primary' : 'admin-btn-secondary'}>
            <History className="w-3.5 h-3.5 inline mr-1" /> Movement History
          </button>
          <button onClick={downloadInventoryReport} className="admin-btn-secondary">
            <Download className="w-3.5 h-3.5 inline mr-1" /> CSV Report
          </button>
        </div>
      </div>

      {summary && (
        <div className="grid grid-cols-2 lg:grid-cols-5 gap-4 text-xs">
          <div className="admin-card p-4"><p className="text-slate-400">Total SKUs</p><p className="text-xl font-bold text-white mt-1">{summary.totalSkus}</p></div>
          <div className="admin-card p-4"><p className="text-slate-400">Total Units</p><p className="text-xl font-bold text-emerald-400 mt-1">{summary.totalUnits}</p></div>
          <div className="admin-card p-4"><p className="text-slate-400">Low Stock (&lt;{summary.lowStockThreshold})</p><p className="text-xl font-bold text-amber-400 mt-1">{summary.lowStockCount}</p></div>
          <div className="admin-card p-4"><p className="text-slate-400">Out of Stock</p><p className="text-xl font-bold text-rose-400 mt-1">{summary.outOfStockCount}</p></div>
          <div className="admin-card p-4"><p className="text-slate-400">Stock Value</p><p className="text-xl font-bold text-white mt-1">{formatINR(summary.totalInventoryValue, 0)}</p></div>
        </div>
      )}

      {tab === 'STOCK' ? (
        <>
          <div className="flex flex-col sm:flex-row gap-3 text-xs">
            <div className="flex gap-2">
              {[
                { key: 'ALL', label: 'All Products' },
                { key: 'ALERT', label: 'All Alerts' },
                { key: 'LOW', label: 'Low Stock' },
                { key: 'OUT', label: 'Out of Stock' },
              ].map((f) => (
                <button
                  key={f.key}
                  onClick={() => setParam('filter', f.key)}
                  className={filter === f.key ? 'admin-btn-primary' : 'admin-btn-secondary'}
                >
                  {f.label}
                </button>
              ))}
            </div>
            <form onSubmit={(e) => { e.preventDefault(); setParam('query', searchDraft.trim()); }} className="relative flex-1">
              <input value={searchDraft} onChange={(e) => setSearchDraft(e.target.value)} placeholder="Search SKU or product…" className="admin-input pl-8" />
              <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-3" />
            </form>
          </div>

          {isLoading ? <LoadingSpinner /> : (
            <div className="admin-card overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs text-slate-300">
                  <thead className="bg-slate-950/70 text-[10px] uppercase text-slate-500">
                    <tr>
                      <th className="p-3">SKU</th>
                      <th className="p-3">Product</th>
                      <th className="p-3">Category</th>
                      <th className="p-3">Stock</th>
                      <th className="p-3">Status</th>
                      <th className="p-3 text-right">Adjust</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/80">
                    {(invPage?.content || []).map((p) => (
                      <tr key={p.id}>
                        <td className="p-3 font-mono">{p.sku}</td>
                        <td className="p-3 font-semibold text-white">{p.name}</td>
                        <td className="p-3">{p.categoryName}</td>
                        <td className={`p-3 font-extrabold ${p.stockQuantity <= 0 ? 'text-rose-400' : p.stockQuantity < 10 ? 'text-amber-400' : 'text-emerald-400'}`}>
                          {p.stockQuantity}
                        </td>
                        <td className="p-3">{humanize(p.status)}</td>
                        <td className="p-3 text-right">
                          <button
                            onClick={() => { setAdjustProduct(p); setNewStock(String(p.stockQuantity)); }}
                            className="admin-btn-secondary py-1.5 px-3 inline-flex items-center gap-1"
                          >
                            <SlidersHorizontal className="w-3.5 h-3.5" /> Adjust
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
          <Pagination page={page} totalPages={invPage?.totalPages ?? 0} onPageChange={(n) => setParam('page', String(n))} />
        </>
      ) : (
        <div className="admin-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs text-slate-300">
              <thead className="bg-slate-950/70 text-[10px] uppercase text-slate-500">
                <tr>
                  <th className="p-3">Time</th>
                  <th className="p-3">SKU / Product</th>
                  <th className="p-3">Change</th>
                  <th className="p-3">Reason</th>
                  <th className="p-3">Note</th>
                  <th className="p-3">Actor</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/80">
                {(movementsPage?.content || []).map((m) => (
                  <tr key={m.id}>
                    <td className="p-3 text-[11px]">{formatDateTime(m.createdAt)}</td>
                    <td className="p-3"><span className="font-semibold text-white">{m.productName}</span> <span className="font-mono text-slate-400">({m.productSku})</span></td>
                    <td className="p-3 font-bold">
                      {m.previousStock} &rarr; {m.newStock}{' '}
                      <span className={m.changeAmount >= 0 ? 'text-emerald-400' : 'text-rose-400'}>
                        ({m.changeAmount >= 0 ? `+${m.changeAmount}` : m.changeAmount})
                      </span>
                    </td>
                    <td className="p-3">{humanize(m.reason)}</td>
                    <td className="p-3 text-slate-400">{m.note || '—'}</td>
                    <td className="p-3">{m.performedByEmail}</td>
                  </tr>
                ))}
                {(movementsPage?.content || []).length === 0 && (
                  <tr><td colSpan={6} className="p-6 text-center text-slate-500">No stock adjustments logged yet.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {adjustProduct && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <form onSubmit={submitAdjustment} className="bg-slate-900 border border-slate-700 rounded-2xl max-w-md w-full p-6 space-y-4 text-xs">
            <div className="flex justify-between items-center">
              <h2 className="text-base font-bold text-white">Adjust Stock — {adjustProduct.sku}</h2>
              <button type="button" onClick={() => setAdjustProduct(null)} className="text-slate-400 hover:text-white"><X className="w-4 h-4" /></button>
            </div>
            <p className="text-slate-400">Current stock for <strong className="text-white">{adjustProduct.name}</strong>: {adjustProduct.stockQuantity}</p>
            <div>
              <label className="admin-label">New Stock Quantity</label>
              <input type="number" required min="0" value={newStock} onChange={(e) => setNewStock(e.target.value)} className="admin-input" />
            </div>
            <div>
              <label className="admin-label">Reason</label>
              <select value={reason} onChange={(e) => setReason(e.target.value)} className="admin-input">
                <option value="RESTOCK">Restock</option>
                <option value="CORRECTION">Inventory Count Correction</option>
                <option value="RETURN">Customer Return</option>
                <option value="DAMAGE">Damaged / Write-off</option>
              </select>
            </div>
            <div>
              <label className="admin-label">Note</label>
              <input value={note} onChange={(e) => setNote(e.target.value)} placeholder="Optional reference or batch note…" className="admin-input" />
            </div>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setAdjustProduct(null)} className="admin-btn-secondary">Cancel</button>
              <button type="submit" disabled={saving} className="admin-btn-primary">{saving ? 'Saving…' : 'Save Adjustment'}</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
