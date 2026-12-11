import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Edit3, Trash2 } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { Announcement } from '../types';
import { toast } from '../store/useToastStore';
import { formatDateTime } from '../lib/format';

const blank = { title: '', content: '', linkUrl: '', active: true, startsAt: '', endsAt: '' };

export const AnnouncementsPage: React.FC = () => {
  const [form, setForm] = useState(blank);
  const [editingId, setEditingId] = useState<number | null>(null);

  const { data: items, refetch } = useQuery<Announcement[]>({
    queryKey: ['admin-announcements'],
    queryFn: async () => (await adminApi.get('/admin/announcements')).data.data,
  });

  const reset = () => { setForm(blank); setEditingId(null); };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const payload = {
        title: form.title,
        content: form.content,
        linkUrl: form.linkUrl.trim() || null,
        active: form.active,
        startsAt: form.startsAt ? `${form.startsAt}:00` : null,
        endsAt: form.endsAt ? `${form.endsAt}:00` : null,
      };
      if (editingId) await adminApi.put(`/admin/announcements/${editingId}`, payload);
      else await adminApi.post('/admin/announcements', payload);
      toast.success('Announcement saved');
      reset();
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const toggle = async (a: Announcement) => {
    try {
      await adminApi.put(`/admin/announcements/${a.id}`, { ...a, active: !a.active });
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const remove = async (a: Announcement) => {
    if (!confirm(`Delete "${a.title}"?`)) return;
    try {
      await adminApi.delete(`/admin/announcements/${a.id}`);
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Announcement Banner Management</h1>
        <p className="text-xs text-slate-400 mt-1">Control storefront top banners with optional scheduled visibility windows.</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <form onSubmit={handleSubmit} className="admin-card p-6 space-y-3 text-xs h-fit">
          <h2 className="text-sm font-bold text-white">{editingId ? 'Edit Announcement' : 'New Announcement'}</h2>
          <div><label className="admin-label">Title</label><input required maxLength={200} value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Message</label><textarea required maxLength={500} rows={3} value={form.content} onChange={(e) => setForm({ ...form, content: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Link (/shop or https://…)</label><input value={form.linkUrl} onChange={(e) => setForm({ ...form, linkUrl: e.target.value })} className="admin-input" /></div>
          <div className="grid grid-cols-2 gap-3">
            <div><label className="admin-label">Schedule Start</label><input type="datetime-local" value={form.startsAt} onChange={(e) => setForm({ ...form, startsAt: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Schedule End</label><input type="datetime-local" value={form.endsAt} onChange={(e) => setForm({ ...form, endsAt: e.target.value })} className="admin-input" /></div>
          </div>
          <label className="flex items-center gap-2 text-slate-300"><input type="checkbox" checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} className="accent-amber-500" /> Active</label>
          <div className="flex gap-2">
            <button type="submit" className="flex-1 admin-btn-primary">Save</button>
            {editingId && <button type="button" onClick={reset} className="admin-btn-secondary">Cancel</button>}
          </div>
        </form>

        <div className="lg:col-span-2 space-y-3">
          {(items || []).map((a) => (
            <div key={a.id} className={`admin-card p-5 text-xs flex justify-between gap-3 ${a.active ? '' : 'opacity-60'}`}>
              <div className="space-y-1">
                <p className="font-bold text-white text-sm">{a.title} {!a.active && <span className="text-amber-400 text-[10px]">(Inactive)</span>}</p>
                <p className="text-slate-300">{a.content}</p>
                {(a.startsAt || a.endsAt) && (
                  <p className="text-[10px] text-slate-400">Window: {formatDateTime(a.startsAt)} &rarr; {formatDateTime(a.endsAt)}</p>
                )}
              </div>
              <div className="flex gap-1.5 shrink-0 items-start">
                <button onClick={() => toggle(a)} className="admin-btn-secondary py-1 px-2.5">{a.active ? 'Unpublish' : 'Publish'}</button>
                <button onClick={() => { setEditingId(a.id); setForm({ title: a.title, content: a.content, linkUrl: a.linkUrl || '', active: a.active, startsAt: a.startsAt ? a.startsAt.slice(0, 16) : '', endsAt: a.endsAt ? a.endsAt.slice(0, 16) : '' }); }} className="p-1 text-slate-300 hover:text-amber-400"><Edit3 className="w-4 h-4" /></button>
                <button onClick={() => remove(a)} className="p-1 text-slate-400 hover:text-rose-400"><Trash2 className="w-4 h-4" /></button>
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
