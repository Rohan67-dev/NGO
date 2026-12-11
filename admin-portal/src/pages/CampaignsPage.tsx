import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Edit3, Trash2 } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { Campaign } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { toast } from '../store/useToastStore';
import { formatINR, humanize } from '../lib/format';

const blank = {
  title: '', description: '', targetAmount: '', currentAmount: '', imageUrl: '',
  startDate: '', endDate: '', status: 'ACTIVE' as Campaign['status'], featured: false,
};

export const CampaignsPage: React.FC = () => {
  const [form, setForm] = useState(blank);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [saving, setSaving] = useState(false);

  const { data: campaigns, isLoading, refetch } = useQuery<Campaign[]>({
    queryKey: ['admin-campaigns'],
    queryFn: async () => (await adminApi.get('/admin/campaigns')).data.data,
  });

  const reset = () => { setForm(blank); setEditingId(null); };

  const edit = (c: Campaign) => {
    setEditingId(c.id);
    setForm({
      title: c.title, description: c.description, targetAmount: String(c.targetAmount),
      currentAmount: String(c.currentAmount ?? ''), imageUrl: c.imageUrl || '',
      startDate: c.startDate || '', endDate: c.endDate || '', status: c.status, featured: c.featured,
    });
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const payload = {
        title: form.title, description: form.description,
        targetAmount: parseFloat(form.targetAmount),
        currentAmount: form.currentAmount ? parseFloat(form.currentAmount) : 0,
        imageUrl: form.imageUrl || null,
        startDate: form.startDate || null,
        endDate: form.endDate || null,
        status: form.status,
        featured: form.featured,
      };
      if (editingId) await adminApi.put(`/admin/campaigns/${editingId}`, payload);
      else await adminApi.post('/admin/campaigns', payload);
      toast.success('Campaign saved');
      reset();
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const remove = async (c: Campaign) => {
    if (!confirm(`Delete campaign "${c.title}"?`)) return;
    try {
      await adminApi.delete(`/admin/campaigns/${c.id}`);
      toast.success('Campaign deleted');
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Campaign Management</h1>
        <p className="text-xs text-slate-400 mt-1">Manage fundraising &amp; relief drives visible on the storefront.</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <form onSubmit={handleSubmit} className="admin-card p-6 space-y-4 h-fit text-xs">
          <h2 className="text-sm font-bold text-white">{editingId ? 'Edit Campaign' : 'New Campaign'}</h2>
          <div><label className="admin-label">Title</label><input required value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} className="admin-input" /></div>
          <div className="grid grid-cols-2 gap-3">
            <div><label className="admin-label">Target (INR)</label><input required type="number" min="1" step="0.01" value={form.targetAmount} onChange={(e) => setForm({ ...form, targetAmount: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Raised (INR)</label><input type="number" min="0" step="0.01" value={form.currentAmount} onChange={(e) => setForm({ ...form, currentAmount: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Start Date</label><input type="date" value={form.startDate} onChange={(e) => setForm({ ...form, startDate: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">End Date</label><input type="date" value={form.endDate} onChange={(e) => setForm({ ...form, endDate: e.target.value })} className="admin-input" /></div>
          </div>
          <div><label className="admin-label">Description</label><textarea required rows={3} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Image URL</label><input value={form.imageUrl} onChange={(e) => setForm({ ...form, imageUrl: e.target.value })} className="admin-input" /></div>
          <div className="grid grid-cols-2 gap-3 items-center">
            <div>
              <label className="admin-label">Status</label>
              <select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value as Campaign['status'] })} className="admin-input">
                {['UPCOMING', 'ACTIVE', 'COMPLETED', 'CANCELLED'].map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
              </select>
            </div>
            <label className="flex items-center gap-2 pt-5 text-slate-300">
              <input type="checkbox" checked={form.featured} onChange={(e) => setForm({ ...form, featured: e.target.checked })} className="accent-amber-500" /> Featured
            </label>
          </div>
          <div className="flex gap-2">
            <button type="submit" disabled={saving} className="flex-1 admin-btn-primary">{editingId ? 'Save Changes' : 'Create Campaign'}</button>
            {editingId && <button type="button" onClick={reset} className="admin-btn-secondary">Cancel</button>}
          </div>
        </form>

        <div className="lg:col-span-2 space-y-3">
          {isLoading ? <LoadingSpinner /> : (campaigns || []).map((c) => (
            <div key={c.id} className="admin-card p-5 space-y-2 text-xs">
              <div className="flex justify-between gap-3">
                <div>
                  <h3 className="font-bold text-white text-sm">{c.title}</h3>
                  <p className="text-slate-400 mt-1">{c.description}</p>
                </div>
                <div className="flex gap-1 shrink-0">
                  <button onClick={() => edit(c)} className="p-1.5 text-slate-300 hover:text-amber-400"><Edit3 className="w-4 h-4" /></button>
                  <button onClick={() => remove(c)} className="p-1.5 text-slate-400 hover:text-rose-400"><Trash2 className="w-4 h-4" /></button>
                </div>
              </div>
              <div className="h-2 rounded-full bg-slate-800 overflow-hidden">
                <div className="h-full bg-emerald-500" style={{ width: `${Math.min(100, c.progressPercentage)}%` }} />
              </div>
              <div className="flex justify-between text-[11px] text-slate-400">
                <span>{formatINR(c.currentAmount, 0)} raised of {formatINR(c.targetAmount, 0)} ({Math.round(c.progressPercentage)}%)</span>
                <span className="font-bold text-amber-300">{humanize(c.status)}</span>
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
