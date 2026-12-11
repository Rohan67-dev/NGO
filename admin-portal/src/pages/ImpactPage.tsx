import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Edit3, Trash2 } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { ImpactMetric, ImpactProject } from '../types';
import { toast } from '../store/useToastStore';
import { humanize } from '../lib/format';

const blankMetric = { title: '', description: '', value: '', unit: '', icon: 'Users', displayOrder: '0', active: true };
const blankProject = { title: '', description: '', location: '', beneficiariesCount: '', imageUrl: '', status: 'ACTIVE' as ImpactProject['status'], startDate: '', endDate: '' };

export const ImpactPage: React.FC = () => {
  const [mForm, setMForm] = useState(blankMetric);
  const [mEditId, setMEditId] = useState<number | null>(null);
  const [pForm, setPForm] = useState(blankProject);
  const [pEditId, setPEditId] = useState<number | null>(null);

  const { data: metrics, refetch: refetchMetrics } = useQuery<ImpactMetric[]>({
    queryKey: ['admin-impact-metrics'],
    queryFn: async () => (await adminApi.get('/admin/impact/metrics')).data.data,
  });

  const { data: projects, refetch: refetchProjects } = useQuery<ImpactProject[]>({
    queryKey: ['admin-impact-projects'],
    queryFn: async () => (await adminApi.get('/admin/impact/projects')).data.data,
  });

  const saveMetric = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const payload = {
        title: mForm.title, description: mForm.description, value: parseInt(mForm.value, 10),
        unit: mForm.unit, icon: mForm.icon, displayOrder: parseInt(mForm.displayOrder || '0', 10), active: mForm.active,
      };
      if (mEditId) await adminApi.put(`/admin/impact/metrics/${mEditId}`, payload);
      else await adminApi.post('/admin/impact/metrics', payload);
      toast.success('Metric saved');
      setMForm(blankMetric);
      setMEditId(null);
      refetchMetrics();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const deleteMetric = async (m: ImpactMetric) => {
    if (!confirm(`Delete metric "${m.title}"?`)) return;
    try {
      await adminApi.delete(`/admin/impact/metrics/${m.id}`);
      refetchMetrics();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const saveProject = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const payload = {
        ...pForm,
        beneficiariesCount: pForm.beneficiariesCount ? parseInt(pForm.beneficiariesCount, 10) : null,
        startDate: pForm.startDate || null,
        endDate: pForm.endDate || null,
        imageUrl: pForm.imageUrl || null,
      };
      if (pEditId) await adminApi.put(`/admin/impact/projects/${pEditId}`, payload);
      else await adminApi.post('/admin/impact/projects', payload);
      toast.success('Project saved');
      setPForm(blankProject);
      setPEditId(null);
      refetchProjects();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const deleteProject = async (p: ImpactProject) => {
    if (!confirm(`Delete project "${p.title}"?`)) return;
    try {
      await adminApi.delete(`/admin/impact/projects/${p.id}`);
      refetchProjects();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-8">
      <div>
        <h1 className="font-heading text-2xl font-bold text-white">Impact Metrics &amp; Field Projects</h1>
        <p className="text-xs text-slate-400 mt-1">Updates reflect immediately on the public Impact Hub and homepage.</p>
      </div>

      <section className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <form onSubmit={saveMetric} className="admin-card p-6 space-y-3 text-xs h-fit">
          <h2 className="text-sm font-bold text-white">{mEditId ? 'Edit Impact Metric' : 'Add Impact Metric'}</h2>
          <div><label className="admin-label">Title</label><input required value={mForm.title} onChange={(e) => setMForm({ ...mForm, title: e.target.value })} className="admin-input" /></div>
          <div className="grid grid-cols-2 gap-3">
            <div><label className="admin-label">Value</label><input required type="number" min="0" value={mForm.value} onChange={(e) => setMForm({ ...mForm, value: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Unit</label><input value={mForm.unit} onChange={(e) => setMForm({ ...mForm, unit: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Icon</label><input value={mForm.icon} onChange={(e) => setMForm({ ...mForm, icon: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Order</label><input type="number" value={mForm.displayOrder} onChange={(e) => setMForm({ ...mForm, displayOrder: e.target.value })} className="admin-input" /></div>
          </div>
          <div><label className="admin-label">Source / Description</label><input value={mForm.description} onChange={(e) => setMForm({ ...mForm, description: e.target.value })} className="admin-input" /></div>
          <label className="flex items-center gap-2 text-slate-300"><input type="checkbox" checked={mForm.active} onChange={(e) => setMForm({ ...mForm, active: e.target.checked })} className="accent-amber-500" /> Active</label>
          <div className="flex gap-2">
            <button type="submit" className="flex-1 admin-btn-primary">Save Metric</button>
            {mEditId && <button type="button" onClick={() => { setMForm(blankMetric); setMEditId(null); }} className="admin-btn-secondary">Cancel</button>}
          </div>
        </form>

        <div className="lg:col-span-2 grid grid-cols-1 sm:grid-cols-2 gap-4 h-fit">
          {(metrics || []).map((m) => (
            <div key={m.id} className="admin-card p-5 text-xs space-y-1">
              <div className="flex justify-between">
                <span className="text-xl font-extrabold text-emerald-400">{m.value.toLocaleString('en-IN')} {m.unit}</span>
                <div className="flex gap-1">
                  <button onClick={() => { setMEditId(m.id); setMForm({ title: m.title, description: m.description || '', value: String(m.value), unit: m.unit || '', icon: m.icon || 'Users', displayOrder: String(m.displayOrder), active: m.active }); }} className="p-1 text-slate-300 hover:text-amber-400"><Edit3 className="w-4 h-4" /></button>
                  <button onClick={() => deleteMetric(m)} className="p-1 text-slate-400 hover:text-rose-400"><Trash2 className="w-4 h-4" /></button>
                </div>
              </div>
              <p className="font-bold text-white">{m.title} {!m.active && <span className="text-amber-400">(hidden)</span>}</p>
              <p className="text-slate-400">{m.description}</p>
            </div>
          ))}
        </div>
      </section>

      <section className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <form onSubmit={saveProject} className="admin-card p-6 space-y-3 text-xs h-fit">
          <h2 className="text-sm font-bold text-white">{pEditId ? 'Edit Field Project' : 'Add Field Project'}</h2>
          <div><label className="admin-label">Title</label><input required value={pForm.title} onChange={(e) => setPForm({ ...pForm, title: e.target.value })} className="admin-input" /></div>
          <div className="grid grid-cols-2 gap-3">
            <div><label className="admin-label">Location</label><input required value={pForm.location} onChange={(e) => setPForm({ ...pForm, location: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Beneficiaries</label><input type="number" min="0" value={pForm.beneficiariesCount} onChange={(e) => setPForm({ ...pForm, beneficiariesCount: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Start Date</label><input type="date" value={pForm.startDate} onChange={(e) => setPForm({ ...pForm, startDate: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">End Date</label><input type="date" value={pForm.endDate} onChange={(e) => setPForm({ ...pForm, endDate: e.target.value })} className="admin-input" /></div>
          </div>
          <div><label className="admin-label">Status</label>
            <select value={pForm.status} onChange={(e) => setPForm({ ...pForm, status: e.target.value as ImpactProject['status'] })} className="admin-input">
              {['PLANNING', 'ACTIVE', 'COMPLETED'].map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
            </select>
          </div>
          <div><label className="admin-label">Image URL</label><input value={pForm.imageUrl} onChange={(e) => setPForm({ ...pForm, imageUrl: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Description</label><textarea required rows={3} value={pForm.description} onChange={(e) => setPForm({ ...pForm, description: e.target.value })} className="admin-input" /></div>
          <div className="flex gap-2">
            <button type="submit" className="flex-1 admin-btn-primary">Save Project</button>
            {pEditId && <button type="button" onClick={() => { setPForm(blankProject); setPEditId(null); }} className="admin-btn-secondary">Cancel</button>}
          </div>
        </form>

        <div className="lg:col-span-2 space-y-3">
          {(projects || []).map((p) => (
            <div key={p.id} className="admin-card p-5 text-xs flex justify-between gap-3">
              <div>
                <p className="font-bold text-white text-sm">{p.title}</p>
                <p className="text-[11px] text-amber-300">{p.location} · {humanize(p.status)} · {p.beneficiariesCount ?? 0} beneficiaries</p>
                <p className="text-slate-400 mt-1">{p.description}</p>
              </div>
              <div className="flex gap-1 shrink-0 items-start">
                <button onClick={() => { setPEditId(p.id); setPForm({ title: p.title, description: p.description, location: p.location, beneficiariesCount: String(p.beneficiariesCount ?? ''), imageUrl: p.imageUrl || '', status: p.status, startDate: p.startDate || '', endDate: p.endDate || '' }); }} className="p-1 text-slate-300 hover:text-amber-400"><Edit3 className="w-4 h-4" /></button>
                <button onClick={() => deleteProject(p)} className="p-1 text-slate-400 hover:text-rose-400"><Trash2 className="w-4 h-4" /></button>
              </div>
            </div>
          ))}
        </div>
      </section>
    </div>
  );
};
