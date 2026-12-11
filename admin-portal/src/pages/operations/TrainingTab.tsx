import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Download, Trash2, Upload } from 'lucide-react';
import { adminApi, getErrorMessage } from '../../api/adminApi';
import { TrainingResource } from '../../types';
import { toast } from '../../store/useToastStore';
import { formatDate, humanize } from '../../lib/format';
import { useAdminAuthStore } from '../../store/useAdminAuthStore';

const RESOURCE_TYPES: TrainingResource['resourceType'][] = ['PDF_MANUAL', 'VIDEO_TUTORIAL', 'SOP_GUIDE', 'TRAINING_RECORD'];
const TOPICS: TrainingResource['topic'][] = [
  'PRODUCT_MANAGEMENT', 'CONTENT_UPDATES', 'ORDER_MANAGEMENT',
  'CAMPAIGN_MANAGEMENT', 'ADMIN_ONBOARDING', 'NGO_REPRESENTATIVE_TRAINING',
];

export const TrainingTab: React.FC = () => {
  const canManage = useAdminAuthStore((s) => s.hasPermission('OPERATIONS_MANAGE'));
  const [form, setForm] = useState({
    title: '', resourceType: 'PDF_MANUAL', topic: 'PRODUCT_MANAGEMENT',
    description: '', instructions: '', externalUrl: '', targetAudience: '',
    traineeName: '', completed: false, completedDate: '',
  });
  const [file, setFile] = useState<File | null>(null);
  const [saving, setSaving] = useState(false);

  const { data: items, refetch } = useQuery<TrainingResource[]>({
    queryKey: ['ops-training'],
    queryFn: async () => (await adminApi.get('/admin/operations/training')).data.data,
  });

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const fd = new FormData();
      Object.entries(form).forEach(([k, v]) => fd.append(k, String(v)));
      if (file) fd.append('file', file);
      await adminApi.post('/admin/operations/training', fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      toast.success('Training resource saved');
      setForm({
        title: '', resourceType: 'PDF_MANUAL', topic: 'PRODUCT_MANAGEMENT',
        description: '', instructions: '', externalUrl: '', targetAudience: '',
        traineeName: '', completed: false, completedDate: '',
      });
      setFile(null);
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const downloadFile = async (tr: TrainingResource) => {
    try {
      const res = await adminApi.get(`/admin/operations/training/${tr.id}/download`, { responseType: 'blob' });
      const url = URL.createObjectURL(res.data as Blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = tr.originalFileName || `training-${tr.id}`;
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 text-xs">
      {canManage && (
        <form onSubmit={handleSubmit} className="admin-card p-6 space-y-3 h-fit">
          <h2 className="text-sm font-bold text-white">Add Training Material / Record</h2>
          <div><label className="admin-label">Title</label><input required value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} className="admin-input" /></div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="admin-label">Type</label>
              <select value={form.resourceType} onChange={(e) => setForm({ ...form, resourceType: e.target.value })} className="admin-input">
                {RESOURCE_TYPES.map((t) => <option key={t} value={t}>{humanize(t)}</option>)}
              </select>
            </div>
            <div>
              <label className="admin-label">Topic</label>
              <select value={form.topic} onChange={(e) => setForm({ ...form, topic: e.target.value })} className="admin-input">
                {TOPICS.map((t) => <option key={t} value={t}>{humanize(t)}</option>)}
              </select>
            </div>
          </div>
          <div><label className="admin-label">Description</label><textarea rows={2} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Step-by-Step Instructions</label><textarea rows={3} value={form.instructions} onChange={(e) => setForm({ ...form, instructions: e.target.value })} placeholder="Instructions for products, content, orders, or campaigns…" className="admin-input" /></div>
          <div className="grid grid-cols-2 gap-2">
            <div><label className="admin-label">NGO Trainee / Rep</label><input value={form.traineeName} onChange={(e) => setForm({ ...form, traineeName: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Completion Date</label><input type="date" value={form.completedDate} onChange={(e) => setForm({ ...form, completedDate: e.target.value })} className="admin-input" /></div>
          </div>
          <label className="flex items-center gap-2 text-slate-300">
            <input type="checkbox" checked={form.completed} onChange={(e) => setForm({ ...form, completed: e.target.checked })} className="accent-amber-500" />
            Training Completed
          </label>
          <div><label className="admin-label">Video / External URL (optional)</label><input value={form.externalUrl} onChange={(e) => setForm({ ...form, externalUrl: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Upload PDF Manual / Video</label><input type="file" onChange={(e) => setFile(e.target.files?.[0] || null)} /></div>
          <button type="submit" disabled={saving} className="w-full admin-btn-primary flex items-center justify-center gap-1.5">
            <Upload className="w-3.5 h-3.5" /> {saving ? 'Uploading…' : 'Save Resource'}
          </button>
        </form>
      )}

      <div className={`${canManage ? 'lg:col-span-2' : 'lg:col-span-3'} space-y-3`}>
        {(items || []).length === 0 && <div className="admin-card p-6 text-slate-500">No training manuals, videos, or completion records added yet.</div>}
        {(items || []).map((tr) => (
          <div key={tr.id} className="admin-card p-5 space-y-2">
            <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-2">
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-bold text-white text-sm">{tr.title}</span>
                  <span className="px-2 py-0.5 rounded-full bg-slate-800 text-amber-300 text-[10px]">{humanize(tr.resourceType)}</span>
                  <span className="px-2 py-0.5 rounded-full bg-slate-800 text-sky-300 text-[10px]">{humanize(tr.topic)}</span>
                  {tr.completed && <span className="px-2 py-0.5 rounded-full bg-emerald-950 text-emerald-300 text-[10px] font-bold">Completed {formatDate(tr.completedDate)}</span>}
                </div>
                {tr.traineeName && <p className="text-[11px] text-slate-400 mt-1">NGO Representative / Trainee: <strong className="text-white">{tr.traineeName}</strong></p>}
              </div>
              <div className="flex gap-2 shrink-0">
                {tr.storedFileName && (
                  <button onClick={() => downloadFile(tr)} className="admin-btn-secondary py-1 px-2.5 flex items-center gap-1">
                    <Download className="w-3.5 h-3.5" /> Download
                  </button>
                )}
                {tr.externalUrl && (
                  <a href={tr.externalUrl} target="_blank" rel="noreferrer" className="admin-btn-secondary py-1 px-2.5">Open Tutorial</a>
                )}
                {canManage && (
                  <button onClick={async () => { if (confirm('Delete resource?')) { await adminApi.delete(`/admin/operations/training/${tr.id}`); refetch(); } }} className="p-1 text-slate-400 hover:text-rose-400"><Trash2 className="w-4 h-4" /></button>
                )}
              </div>
            </div>
            {tr.description && <p className="text-slate-300">{tr.description}</p>}
            {tr.instructions && <p className="p-3 rounded-xl bg-slate-950 border border-slate-800 text-slate-300 whitespace-pre-line">{tr.instructions}</p>}
          </div>
        ))}
      </div>
    </div>
  );
};
