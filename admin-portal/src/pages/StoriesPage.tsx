import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Edit3, Trash2 } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { ImpactStory, Page } from '../types';
import { toast } from '../store/useToastStore';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { formatDate } from '../lib/format';

const blank = { title: '', excerpt: '', content: '', author: '', imageUrl: '', published: true };

export const StoriesPage: React.FC = () => {
  const [form, setForm] = useState(blank);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [saving, setSaving] = useState(false);

  const { data, isLoading, refetch } = useQuery<Page<ImpactStory>>({
    queryKey: ['admin-stories'],
    queryFn: async () => (await adminApi.get('/admin/stories', { params: { size: 100 } })).data.data,
  });

  const reset = () => { setForm(blank); setEditingId(null); };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const payload = { ...form, imageUrl: form.imageUrl || null };
      if (editingId) await adminApi.put(`/admin/stories/${editingId}`, payload);
      else await adminApi.post('/admin/stories', payload);
      toast.success(form.published ? 'Story published' : 'Draft saved');
      reset();
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const remove = async (s: ImpactStory) => {
    if (!confirm(`Delete story "${s.title}"?`)) return;
    try {
      await adminApi.delete(`/admin/stories/${s.id}`);
      toast.success('Story deleted');
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Impact Stories CMS</h1>
        <p className="text-xs text-slate-400 mt-1">Create, publish, or keep drafts of artisan and community impact stories.</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <form onSubmit={handleSubmit} className="admin-card p-6 space-y-3 text-xs h-fit">
          <h2 className="text-sm font-bold text-white">{editingId ? 'Edit Story' : 'New Story'}</h2>
          <div><label className="admin-label">Title</label><input required value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Author</label><input value={form.author} onChange={(e) => setForm({ ...form, author: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Excerpt</label><textarea required rows={2} value={form.excerpt} onChange={(e) => setForm({ ...form, excerpt: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Content</label><textarea required rows={6} value={form.content} onChange={(e) => setForm({ ...form, content: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Image URL</label><input value={form.imageUrl} onChange={(e) => setForm({ ...form, imageUrl: e.target.value })} className="admin-input" /></div>
          <label className="flex items-center gap-2 text-slate-300"><input type="checkbox" checked={form.published} onChange={(e) => setForm({ ...form, published: e.target.checked })} className="accent-amber-500" /> Published</label>
          <div className="flex gap-2">
            <button type="submit" disabled={saving} className="flex-1 admin-btn-primary">{editingId ? 'Save Changes' : 'Save Story'}</button>
            {editingId && <button type="button" onClick={reset} className="admin-btn-secondary">Cancel</button>}
          </div>
        </form>

        <div className="lg:col-span-2 space-y-3">
          {isLoading ? <LoadingSpinner /> : (data?.content || []).map((s) => (
            <div key={s.id} className="admin-card p-5 text-xs space-y-1.5">
              <div className="flex justify-between gap-2">
                <h3 className="font-bold text-white text-sm">{s.title} {!s.published && <span className="text-amber-400 text-[10px]">(Draft)</span>}</h3>
                <div className="flex gap-1 shrink-0">
                  <button onClick={() => { setEditingId(s.id); setForm({ title: s.title, excerpt: s.excerpt, content: s.content, author: s.author || '', imageUrl: s.imageUrl || '', published: s.published }); }} className="p-1 text-slate-300 hover:text-amber-400"><Edit3 className="w-4 h-4" /></button>
                  <button onClick={() => remove(s)} className="p-1 text-slate-400 hover:text-rose-400"><Trash2 className="w-4 h-4" /></button>
                </div>
              </div>
              <p className="text-[11px] text-slate-400">{s.author || 'Staff'} · {formatDate(s.publishedAt)}</p>
              <p className="text-slate-300">{s.excerpt}</p>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
