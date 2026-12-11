import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Edit3, Eye, EyeOff, Trash2 } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { Category } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { toast } from '../store/useToastStore';
import { useAdminAuthStore } from '../store/useAdminAuthStore';

const blank = { name: '', description: '', imageUrl: '' };

export const CategoriesPage: React.FC = () => {
  const canWrite = useAdminAuthStore((s) => s.hasPermission('CATEGORIES_WRITE'));
  const [form, setForm] = useState(blank);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [saving, setSaving] = useState(false);

  const { data: categories, isLoading, refetch } = useQuery<Category[]>({
    queryKey: ['admin-categories'],
    queryFn: async () => (await adminApi.get('/admin/categories')).data.data,
  });

  const reset = () => { setForm(blank); setEditingId(null); };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      if (editingId) {
        const current = categories?.find((c) => c.id === editingId);
        await adminApi.put(`/admin/categories/${editingId}`, { ...form, active: current?.active ?? true });
        toast.success('Category updated');
      } else {
        await adminApi.post('/admin/categories', form);
        toast.success('Category created');
      }
      reset();
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const toggleActive = async (c: Category) => {
    try {
      await adminApi.put(`/admin/categories/${c.id}`, { name: c.name, description: c.description, imageUrl: c.imageUrl, active: !c.active });
      toast.success(c.active ? 'Category hidden' : 'Category visible');
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const remove = async (c: Category) => {
    if (!confirm(`Delete category "${c.name}"?`)) return;
    try {
      await adminApi.delete(`/admin/categories/${c.id}`);
      toast.success('Category deleted');
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Category Management</h1>
        <p className="text-xs text-slate-400 mt-1">Organize storefront collections. Categories containing products cannot be deleted.</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {canWrite && (
          <form onSubmit={handleSubmit} className="admin-card p-6 space-y-4 h-fit">
            <h2 className="text-sm font-bold text-white">{editingId ? 'Edit Category' : 'Add Category'}</h2>
            <div><label className="admin-label">Name</label><input required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Description</label><textarea rows={3} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Banner URL</label><input value={form.imageUrl} onChange={(e) => setForm({ ...form, imageUrl: e.target.value })} className="admin-input" /></div>
            <div className="flex gap-2">
              <button type="submit" disabled={saving} className="flex-1 admin-btn-primary">{editingId ? 'Save Changes' : 'Create Category'}</button>
              {editingId && <button type="button" onClick={reset} className="admin-btn-secondary">Cancel</button>}
            </div>
          </form>
        )}

        <div className={`${canWrite ? 'lg:col-span-2' : 'lg:col-span-3'} admin-card p-6 space-y-3`}>
          {isLoading ? <LoadingSpinner /> : (categories || []).map((cat) => (
            <div key={cat.id} className={`p-4 rounded-xl bg-slate-950 border border-slate-800 flex items-center justify-between gap-3 text-xs ${cat.active ? '' : 'opacity-60'}`}>
              <div>
                <p className="font-bold text-white text-sm">{cat.name} {!cat.active && <span className="text-[10px] text-amber-400">(Hidden)</span>}</p>
                <p className="text-slate-400">{cat.description}</p>
                <p className="text-[10px] text-emerald-400 font-mono mt-1">/{cat.slug} · {cat.productCount ?? 0} products</p>
              </div>
              {canWrite && (
                <div className="flex gap-1 shrink-0">
                  <button onClick={() => { setEditingId(cat.id); setForm({ name: cat.name, description: cat.description || '', imageUrl: cat.imageUrl || '' }); }} className="p-1.5 text-slate-300 hover:text-amber-400" aria-label={`Edit ${cat.name}`}><Edit3 className="w-4 h-4" /></button>
                  <button onClick={() => toggleActive(cat)} className="p-1.5 text-slate-300 hover:text-amber-300" aria-label={cat.active ? 'Hide' : 'Show'}>{cat.active ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}</button>
                  <button onClick={() => remove(cat)} disabled={(cat.productCount ?? 0) > 0} className="p-1.5 text-slate-400 hover:text-rose-400 disabled:opacity-30" aria-label={`Delete ${cat.name}`}><Trash2 className="w-4 h-4" /></button>
                </div>
              )}
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
