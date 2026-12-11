import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, Download, Edit3, X } from 'lucide-react';
import { adminApi, getErrorMessage } from '../../api/adminApi';
import { SeoAuditProduct, SeoAuditResponse } from '../../types';
import { LoadingSpinner } from '../../components/LoadingSpinner';
import { toast } from '../../store/useToastStore';
import { useAdminAuthStore } from '../../store/useAdminAuthStore';

export const ContentSeoTab: React.FC = () => {
  const canManage = useAdminAuthStore((s) => s.hasPermission('OPERATIONS_MANAGE'));
  const [editing, setEditing] = useState<SeoAuditProduct | null>(null);
  const [form, setForm] = useState({ seoTitle: '', seoDescription: '', seoKeywords: '', tags: '', listingStatus: '' });
  const [saving, setSaving] = useState(false);

  const { data, isLoading, refetch } = useQuery<SeoAuditResponse>({
    queryKey: ['ops-seo-audit'],
    queryFn: async () => (await adminApi.get('/admin/operations/seo-audit')).data.data,
  });

  const openEdit = (p: SeoAuditProduct) => {
    setEditing(p);
    setForm({
      seoTitle: p.seoTitle || '',
      seoDescription: p.seoDescription || '',
      seoKeywords: p.seoKeywords || '',
      tags: p.tags || '',
      listingStatus: p.listingStatus || '',
    });
  };

  const saveSeo = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editing) return;
    setSaving(true);
    try {
      await adminApi.put(`/admin/operations/products/${editing.id}/seo`, form);
      toast.success('Product SEO & marketplace fields saved');
      setEditing(null);
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const downloadFeed = async () => {
    try {
      const res = await adminApi.get('/admin/operations/google-feed.xml', { responseType: 'blob' });
      const url = URL.createObjectURL(res.data as Blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'google-merchant-feed.xml';
      a.click();
      URL.revokeObjectURL(url);
      toast.success('Google Merchant XML feed downloaded');
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  if (isLoading || !data) return <LoadingSpinner label="Auditing catalog SEO & Google feed…" />;

  return (
    <div className="space-y-6 text-xs">
      <div className="grid grid-cols-2 md:grid-cols-5 gap-4">
        <div className="admin-card p-4"><p className="text-slate-400">SEO Readiness</p><p className="text-xl font-bold text-emerald-400 mt-1">{data.seoReadinessPercent}%</p></div>
        <div className="admin-card p-4"><p className="text-slate-400">Missing SEO Meta</p><p className="text-xl font-bold text-amber-400 mt-1">{data.missingSeoMetaCount}</p></div>
        <div className="admin-card p-4"><p className="text-slate-400">Missing Images</p><p className="text-xl font-bold text-rose-400 mt-1">{data.missingImagesCount}</p></div>
        <div className="admin-card p-4"><p className="text-slate-400">Uploaded Listings</p><p className="text-xl font-bold text-white mt-1">{data.uploadedListingCount}</p></div>
        <div className="admin-card p-4"><p className="text-slate-400">Active Impact Items</p><p className="text-xl font-bold text-sky-400 mt-1">{data.activeCampaignsCount + data.activeProjectsCount + data.publishedStoriesCount}</p></div>
      </div>

      {/* Real Integration Configuration Check */}
      <div className="admin-card p-5 space-y-3">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-sm font-bold text-white">Google Marketplace, Analytics &amp; Search Console Status</h2>
            <p className="text-[11px] text-slate-400">Live configuration check. External search metrics are never simulated when credentials are not set.</p>
          </div>
          <button onClick={downloadFeed} className="admin-btn-primary flex items-center gap-1.5">
            <Download className="w-3.5 h-3.5" /> Download Google Merchant Feed (XML)
          </button>
        </div>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          {[
            { label: 'Google Analytics (GA4)', ok: data.integrations.ga4Configured, val: data.integrations.ga4Property, env: 'GA4_MEASUREMENT_ID' },
            { label: 'Google Search Console', ok: data.integrations.searchConsoleConfigured, val: data.integrations.searchConsoleProperty, env: 'GOOGLE_SEARCH_CONSOLE_PROPERTY' },
            { label: 'Google Merchant Center', ok: data.integrations.googleMerchantConfigured, val: data.integrations.googleMerchantId, env: 'GOOGLE_MERCHANT_ID' },
          ].map((item) => (
            <div key={item.label} className="p-3.5 rounded-xl bg-slate-950 border border-slate-800 space-y-1">
              <p className="font-semibold text-white flex items-center gap-1.5">
                {item.ok ? <CheckCircle2 className="w-4 h-4 text-emerald-400" /> : <AlertCircle className="w-4 h-4 text-amber-400" />}
                {item.label}
              </p>
              <p className="text-[11px] text-slate-400">
                {item.ok ? `Configured: ${item.val}` : `Not configured — set ${item.env} on backend server`}
              </p>
            </div>
          ))}
        </div>
      </div>

      {/* Product SEO & Listing Table */}
      <div className="admin-card overflow-hidden">
        <div className="p-4 border-b border-slate-800">
          <h2 className="text-sm font-bold text-white">Product SEO, Tags &amp; Marketplace Listing Audit</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-slate-300">
            <thead className="bg-slate-950/70 text-[10px] uppercase text-slate-500">
              <tr>
                <th className="p-3">SKU / Product</th>
                <th className="p-3">Listing Status</th>
                <th className="p-3">SEO Title &amp; Tags</th>
                <th className="p-3">Technical SEO Flags</th>
                {canManage && <th className="p-3 text-right">Edit SEO</th>}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/80">
              {data.products.map((p) => (
                <tr key={p.id}>
                  <td className="p-3">
                    <p className="font-semibold text-white">{p.name}</p>
                    <p className="font-mono text-[10px] text-slate-400">{p.sku}</p>
                  </td>
                  <td className="p-3">{p.listingStatus || 'Not set'}</td>
                  <td className="p-3 max-w-xs">
                    <p className="truncate text-white">{p.seoTitle || '—'}</p>
                    <p className="truncate text-[10px] text-slate-400">{p.tags || 'No tags'}</p>
                  </td>
                  <td className="p-3">
                    {p.flags.length === 0 ? (
                      <span className="text-emerald-400 font-semibold">SEO Complete</span>
                    ) : (
                      <div className="flex flex-wrap gap-1">
                        {p.flags.map((f) => (
                          <span key={f} className="px-2 py-0.5 rounded-full bg-amber-950/70 border border-amber-800 text-amber-300 text-[10px]">{f}</span>
                        ))}
                      </div>
                    )}
                  </td>
                  {canManage && (
                    <td className="p-3 text-right">
                      <button onClick={() => openEdit(p)} className="admin-btn-secondary py-1 px-2.5 inline-flex items-center gap-1">
                        <Edit3 className="w-3.5 h-3.5" /> Edit
                      </button>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {editing && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <form onSubmit={saveSeo} className="bg-slate-900 border border-slate-700 rounded-2xl max-w-lg w-full p-6 space-y-4">
            <div className="flex justify-between items-center">
              <h3 className="text-sm font-bold text-white">SEO &amp; Google Listing — {editing.sku}</h3>
              <button type="button" onClick={() => setEditing(null)} className="text-slate-400 hover:text-white"><X className="w-4 h-4" /></button>
            </div>
            <div><label className="admin-label">SEO Title</label><input value={form.seoTitle} onChange={(e) => setForm({ ...form, seoTitle: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">SEO Meta Description</label><textarea rows={3} value={form.seoDescription} onChange={(e) => setForm({ ...form, seoDescription: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">SEO Keywords</label><input value={form.seoKeywords} onChange={(e) => setForm({ ...form, seoKeywords: e.target.value })} placeholder="warli art, tribal handicraft, eco gift" className="admin-input" /></div>
            <div><label className="admin-label">Product Tags</label><input value={form.tags} onChange={(e) => setForm({ ...form, tags: e.target.value })} placeholder="handmade, jute, artisan" className="admin-input" /></div>
            <div><label className="admin-label">Google / Marketplace Listing Status</label><input value={form.listingStatus} onChange={(e) => setForm({ ...form, listingStatus: e.target.value })} placeholder="e.g. Uploaded, Pending Review, Disapproved" className="admin-input" /></div>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setEditing(null)} className="admin-btn-secondary">Cancel</button>
              <button type="submit" disabled={saving} className="admin-btn-primary">{saving ? 'Saving…' : 'Save SEO'}</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
