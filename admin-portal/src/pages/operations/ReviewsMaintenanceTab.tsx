import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Edit3, Trash2 } from 'lucide-react';
import { adminApi, getErrorMessage } from '../../api/adminApi';
import { MaintenanceTask, Page, WebsiteReview } from '../../types';
import { Pagination } from '../../components/Pagination';
import { toast } from '../../store/useToastStore';
import { formatDate, humanize } from '../../lib/format';
import { useAdminAuthStore } from '../../store/useAdminAuthStore';

const REVIEW_AREAS = [
  'TEMPLATE_SELECTION', 'DESIGN_REVIEW', 'WEBSITE_CONTENT', 'PRODUCT_NAVIGATION',
  'PRODUCT_DETAIL', 'PRODUCT_TAGS_IMAGES', 'SHOPPING_EXPERIENCE', 'PRODUCT_SEARCH', 'CHECKOUT_TESTING',
];
const MAINT_CATEGORIES = [
  'BUG', 'SECURITY', 'PERFORMANCE', 'SPEED', 'TECHNICAL_ERROR', 'SEO_ISSUE',
  'CONTENT_UPDATE', 'PRODUCT_UPDATE', 'ANNUAL_MAINTENANCE',
];

export const ReviewsMaintenanceTab: React.FC = () => {
  const canManage = useAdminAuthStore((s) => s.hasPermission('OPERATIONS_MANAGE'));

  const [revForm, setRevForm] = useState({
    reviewArea: 'DESIGN_REVIEW', title: '', status: 'PENDING', findings: '', actionItems: '', reviewedDate: '', nextReviewDate: '',
  });
  const [revEditId, setRevEditId] = useState<number | null>(null);

  const [mStatusFilter, setMStatusFilter] = useState('');
  const [mAnnualOnly, setMAnnualOnly] = useState(false);
  const [mPage, setMPage] = useState(0);
  const [mForm, setMForm] = useState({
    title: '', category: 'BUG', priority: 'MEDIUM', status: 'OPEN', description: '',
    resolutionNotes: '', affectedArea: '', assignedTo: '', scheduledDate: '', annualRecurring: false,
  });
  const [mEditId, setMEditId] = useState<number | null>(null);

  const { data: reviews, refetch: refetchReviews } = useQuery<WebsiteReview[]>({
    queryKey: ['ops-reviews'],
    queryFn: async () => (await adminApi.get('/admin/operations/reviews')).data.data,
  });

  const { data: maintPage, refetch: refetchMaint } = useQuery<Page<MaintenanceTask>>({
    queryKey: ['ops-maintenance', mStatusFilter, mAnnualOnly, mPage],
    queryFn: async () =>
      (await adminApi.get('/admin/operations/maintenance', {
        params: { status: mStatusFilter || undefined, annualOnly: mAnnualOnly, page: mPage, size: 15 },
      })).data.data,
  });

  const saveReview = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      if (revEditId) await adminApi.put(`/admin/operations/reviews/${revEditId}`, revForm);
      else await adminApi.post('/admin/operations/reviews', revForm);
      toast.success('Website review saved');
      setRevEditId(null);
      setRevForm({ reviewArea: 'DESIGN_REVIEW', title: '', status: 'PENDING', findings: '', actionItems: '', reviewedDate: '', nextReviewDate: '' });
      refetchReviews();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const saveMaint = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      if (mEditId) await adminApi.put(`/admin/operations/maintenance/${mEditId}`, mForm);
      else await adminApi.post('/admin/operations/maintenance', mForm);
      toast.success('Maintenance task saved');
      setMEditId(null);
      setMForm({ title: '', category: 'BUG', priority: 'MEDIUM', status: 'OPEN', description: '', resolutionNotes: '', affectedArea: '', assignedTo: '', scheduledDate: '', annualRecurring: false });
      refetchMaint();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-8 text-xs">
      {/* Design & Storefront Reviews */}
      <section className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {canManage && (
          <form onSubmit={saveReview} className="admin-card p-6 space-y-3 h-fit">
            <h2 className="text-sm font-bold text-white">{revEditId ? 'Edit Website Review' : 'Record Design / UX Review'}</h2>
            <div>
              <label className="admin-label">Review Area</label>
              <select value={revForm.reviewArea} onChange={(e) => setRevForm({ ...revForm, reviewArea: e.target.value })} className="admin-input">
                {REVIEW_AREAS.map((a) => <option key={a} value={a}>{humanize(a)}</option>)}
              </select>
            </div>
            <div><label className="admin-label">Title</label><input required value={revForm.title} onChange={(e) => setRevForm({ ...revForm, title: e.target.value })} className="admin-input" /></div>
            <div>
              <label className="admin-label">Status</label>
              <select value={revForm.status} onChange={(e) => setRevForm({ ...revForm, status: e.target.value })} className="admin-input">
                {['PENDING', 'IN_REVIEW', 'APPROVED', 'NEEDS_CHANGES'].map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
              </select>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div><label className="admin-label">Reviewed Date</label><input type="date" value={revForm.reviewedDate} onChange={(e) => setRevForm({ ...revForm, reviewedDate: e.target.value })} className="admin-input" /></div>
              <div><label className="admin-label">Next Review</label><input type="date" value={revForm.nextReviewDate} onChange={(e) => setRevForm({ ...revForm, nextReviewDate: e.target.value })} className="admin-input" /></div>
            </div>
            <div><label className="admin-label">Findings</label><textarea rows={2} value={revForm.findings} onChange={(e) => setRevForm({ ...revForm, findings: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Action Items</label><textarea rows={2} value={revForm.actionItems} onChange={(e) => setRevForm({ ...revForm, actionItems: e.target.value })} className="admin-input" /></div>
            <div className="flex gap-2">
              <button type="submit" className="flex-1 admin-btn-primary">Save Review</button>
              {revEditId && <button type="button" onClick={() => setRevEditId(null)} className="admin-btn-secondary">Cancel</button>}
            </div>
          </form>
        )}

        <div className={`${canManage ? 'lg:col-span-2' : 'lg:col-span-3'} space-y-3`}>
          <h2 className="text-sm font-bold text-white">Storefront Review Checklist &amp; Audit History</h2>
          {(reviews || []).length === 0 && <div className="admin-card p-5 text-slate-500">No website reviews recorded yet.</div>}
          {(reviews || []).map((r) => (
            <div key={r.id} className="admin-card p-4 flex justify-between gap-3">
              <div className="space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-bold text-white text-sm">{r.title}</span>
                  <span className="px-2 py-0.5 rounded-full bg-slate-800 text-[10px] text-amber-300">{humanize(r.reviewArea)}</span>
                  <span className="px-2 py-0.5 rounded-full bg-emerald-950 text-emerald-300 text-[10px] font-bold">{humanize(r.status)}</span>
                </div>
                {r.findings && <p className="text-slate-300">{r.findings}</p>}
                <p className="text-[10px] text-slate-500">Reviewer: {r.reviewerEmail} · Reviewed: {formatDate(r.reviewedDate)} · Next: {formatDate(r.nextReviewDate)}</p>
              </div>
              {canManage && (
                <div className="flex gap-1 shrink-0 items-start">
                  <button onClick={() => { setRevEditId(r.id); setRevForm({ reviewArea: r.reviewArea, title: r.title, status: r.status, findings: r.findings || '', actionItems: r.actionItems || '', reviewedDate: r.reviewedDate || '', nextReviewDate: r.nextReviewDate || '' }); }} className="p-1 text-slate-300 hover:text-amber-400"><Edit3 className="w-4 h-4" /></button>
                  <button onClick={async () => { if (confirm('Delete review?')) { await adminApi.delete(`/admin/operations/reviews/${r.id}`); refetchReviews(); } }} className="p-1 text-slate-400 hover:text-rose-400"><Trash2 className="w-4 h-4" /></button>
                </div>
              )}
            </div>
          ))}
        </div>
      </section>

      {/* Quality, Security, Content Updates & Annual Maintenance Tracker */}
      <section className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {canManage && (
          <form onSubmit={saveMaint} className="admin-card p-6 space-y-3 h-fit">
            <h2 className="text-sm font-bold text-white">{mEditId ? 'Update Maintenance Task' : 'Log Maintenance / Security Issue'}</h2>
            <div><label className="admin-label">Title</label><input required value={mForm.title} onChange={(e) => setMForm({ ...mForm, title: e.target.value })} className="admin-input" /></div>
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="admin-label">Category</label>
                <select value={mForm.category} onChange={(e) => setMForm({ ...mForm, category: e.target.value })} className="admin-input">
                  {MAINT_CATEGORIES.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}
                </select>
              </div>
              <div>
                <label className="admin-label">Priority</label>
                <select value={mForm.priority} onChange={(e) => setMForm({ ...mForm, priority: e.target.value })} className="admin-input">
                  {['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map((p) => <option key={p} value={p}>{humanize(p)}</option>)}
                </select>
              </div>
              <div>
                <label className="admin-label">Status</label>
                <select value={mForm.status} onChange={(e) => setMForm({ ...mForm, status: e.target.value })} className="admin-input">
                  {['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'].map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                </select>
              </div>
              <div><label className="admin-label">Scheduled Date</label><input type="date" value={mForm.scheduledDate} onChange={(e) => setMForm({ ...mForm, scheduledDate: e.target.value })} className="admin-input" /></div>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div><label className="admin-label">Affected Area</label><input value={mForm.affectedArea} onChange={(e) => setMForm({ ...mForm, affectedArea: e.target.value })} placeholder="e.g. Checkout / Shop" className="admin-input" /></div>
              <div><label className="admin-label">Assigned To</label><input value={mForm.assignedTo} onChange={(e) => setMForm({ ...mForm, assignedTo: e.target.value })} placeholder="Team member" className="admin-input" /></div>
            </div>
            <div><label className="admin-label">Description</label><textarea required rows={3} value={mForm.description} onChange={(e) => setMForm({ ...mForm, description: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Resolution Notes</label><textarea rows={2} value={mForm.resolutionNotes} onChange={(e) => setMForm({ ...mForm, resolutionNotes: e.target.value })} className="admin-input" /></div>
            <label className="flex items-center gap-2 text-slate-300">
              <input type="checkbox" checked={mForm.annualRecurring} onChange={(e) => setMForm({ ...mForm, annualRecurring: e.target.checked })} className="accent-amber-500" />
              Annual Maintenance Schedule Item
            </label>
            <div className="flex gap-2">
              <button type="submit" className="flex-1 admin-btn-primary">Save Task</button>
              {mEditId && <button type="button" onClick={() => setMEditId(null)} className="admin-btn-secondary">Cancel</button>}
            </div>
          </form>
        )}

        <div className={`${canManage ? 'lg:col-span-2' : 'lg:col-span-3'} space-y-3`}>
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-sm font-bold text-white">Quality, Security &amp; Maintenance Log</h2>
            <div className="flex gap-2">
              <select value={mStatusFilter} onChange={(e) => { setMStatusFilter(e.target.value); setMPage(0); }} className="admin-input w-36 py-1.5">
                <option value="">All statuses</option>
                {['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'].map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
              </select>
              <button onClick={() => { setMAnnualOnly((v) => !v); setMPage(0); }} className={mAnnualOnly ? 'admin-btn-primary py-1.5 px-3' : 'admin-btn-secondary py-1.5 px-3'}>
                Annual Schedule
              </button>
            </div>
          </div>
          {(maintPage?.content || []).length === 0 && <div className="admin-card p-5 text-slate-500">No maintenance tasks logged.</div>}
          {(maintPage?.content || []).map((t) => (
            <div key={t.id} className="admin-card p-4 flex justify-between gap-3">
              <div className="space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-bold text-white text-sm">{t.title}</span>
                  <span className="px-2 py-0.5 rounded-full bg-slate-800 text-[10px] text-amber-300">{humanize(t.category)}</span>
                  <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${t.priority === 'CRITICAL' ? 'bg-rose-950 text-rose-300' : 'bg-slate-800 text-slate-300'}`}>{t.priority}</span>
                  <span className="px-2 py-0.5 rounded-full bg-sky-950 text-sky-300 text-[10px] font-bold">{humanize(t.status)}</span>
                </div>
                <p className="text-slate-300">{t.description}</p>
                {t.resolutionNotes && <p className="text-emerald-300 text-[11px]">Resolution: {t.resolutionNotes}</p>}
                <p className="text-[10px] text-slate-500">Assignee: {t.assignedTo || 'Unassigned'} · Scheduled: {formatDate(t.scheduledDate)} · Completed: {formatDate(t.completedDate)}</p>
              </div>
              {canManage && (
                <div className="flex gap-1 shrink-0 items-start">
                  <button onClick={() => { setMEditId(t.id); setMForm({ title: t.title, category: t.category, priority: t.priority, status: t.status, description: t.description, resolutionNotes: t.resolutionNotes || '', affectedArea: t.affectedArea || '', assignedTo: t.assignedTo || '', scheduledDate: t.scheduledDate || '', annualRecurring: t.annualRecurring }); }} className="p-1 text-slate-300 hover:text-amber-400"><Edit3 className="w-4 h-4" /></button>
                  <button onClick={async () => { if (confirm('Delete maintenance task?')) { await adminApi.delete(`/admin/operations/maintenance/${t.id}`); refetchMaint(); } }} className="p-1 text-slate-400 hover:text-rose-400"><Trash2 className="w-4 h-4" /></button>
                </div>
              )}
            </div>
          ))}
          <Pagination page={mPage} totalPages={maintPage?.totalPages ?? 0} onPageChange={setMPage} />
        </div>
      </section>
    </div>
  );
};
