import React, { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Download, Lock, Trash2, Upload } from 'lucide-react';
import { adminApi, getErrorMessage } from '../../api/adminApi';
import { ProjectDocument } from '../../types';
import { useAdminAuthStore } from '../../store/useAdminAuthStore';
import { toast } from '../../store/useToastStore';
import { formatDateTime, humanize } from '../../lib/format';

const DOC_CATEGORIES = [
  'REQUIREMENTS',
  'DOMAIN_REGISTRATION',
  'HOSTING_INFRASTRUCTURE',
  'TECHNICAL_SPECIFICATION',
  'ESTIMATE_QUOTATION',
  'PRICING_AGREEMENT',
  'WARLI_ART_ORGANIZATION',
  'OTHER',
];

export const ProjectDocsTab: React.FC = () => {
  const canManage = useAdminAuthStore((s) => s.hasPermission('OPERATIONS_MANAGE'));
  const isSuperAdmin = useAdminAuthStore((s) => s.hasPermission('OPERATIONS_CONFIDENTIAL'));

  const [profile, setProfile] = useState<Record<string, string>>({});
  const [savingProfile, setSavingProfile] = useState(false);

  const [docForm, setDocForm] = useState({
    title: '', category: 'REQUIREMENTS', summary: '', referenceInfo: '', externalUrl: '', confidential: false,
  });
  const [docFile, setDocFile] = useState<File | null>(null);
  const [savingDoc, setSavingDoc] = useState(false);

  const { data: profileData, refetch: refetchProfile } = useQuery<Record<string, string>>({
    queryKey: ['ops-project-profile'],
    queryFn: async () => (await adminApi.get('/admin/operations/project-profile')).data.data,
  });

  const { data: documents, refetch: refetchDocs } = useQuery<ProjectDocument[]>({
    queryKey: ['ops-documents'],
    queryFn: async () => (await adminApi.get('/admin/operations/documents')).data.data,
  });

  useEffect(() => {
    if (profileData) setProfile(profileData);
  }, [profileData]);

  const saveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingProfile(true);
    try {
      await adminApi.put('/admin/operations/project-profile', profile);
      toast.success('Project & infrastructure profile saved');
      refetchProfile();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSavingProfile(false);
    }
  };

  const uploadDocument = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingDoc(true);
    try {
      const fd = new FormData();
      fd.append('title', docForm.title);
      fd.append('category', docForm.category);
      fd.append('summary', docForm.summary);
      fd.append('referenceInfo', docForm.referenceInfo);
      fd.append('externalUrl', docForm.externalUrl);
      fd.append('confidential', String(docForm.confidential));
      if (docFile) fd.append('file', docFile);

      await adminApi.post('/admin/operations/documents', fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      toast.success('Project document saved');
      setDocForm({ title: '', category: 'REQUIREMENTS', summary: '', referenceInfo: '', externalUrl: '', confidential: false });
      setDocFile(null);
      refetchDocs();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSavingDoc(false);
    }
  };

  const downloadDoc = async (doc: ProjectDocument) => {
    try {
      const res = await adminApi.get(`/admin/operations/documents/${doc.id}/download`, { responseType: 'blob' });
      const url = URL.createObjectURL(res.data as Blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = doc.originalFileName || `document-${doc.id}`;
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const removeDoc = async (doc: ProjectDocument) => {
    if (!confirm(`Delete document "${doc.title}"?`)) return;
    try {
      await adminApi.delete(`/admin/operations/documents/${doc.id}`);
      toast.success('Document deleted');
      refetchDocs();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6 text-xs">
      <form onSubmit={saveProfile} className="admin-card p-6 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
          <div>
            <h2 className="text-sm font-bold text-white">Organization, Warli Art &amp; Infrastructure Metadata</h2>
            <p className="text-[11px] text-slate-400">Non-secret domain, hosting, and organization records. Passwords and API secrets are never stored or displayed here.</p>
          </div>
          {canManage && (
            <button type="submit" disabled={savingProfile} className="admin-btn-primary">
              {savingProfile ? 'Saving…' : 'Save Profile'}
            </button>
          )}
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          <div><label className="admin-label">Domain Name</label><input disabled={!canManage} value={profile.ops_domain_name || ''} onChange={(e) => setProfile({ ...profile, ops_domain_name: e.target.value })} placeholder="e.g. warliheritage.org" className="admin-input" /></div>
          <div><label className="admin-label">Registrar</label><input disabled={!canManage} value={profile.ops_domain_registrar || ''} onChange={(e) => setProfile({ ...profile, ops_domain_registrar: e.target.value })} placeholder="Registrar name" className="admin-input" /></div>
          <div><label className="admin-label">Domain Renewal Date</label><input disabled={!canManage} type="date" value={profile.ops_domain_renewal_date || ''} onChange={(e) => setProfile({ ...profile, ops_domain_renewal_date: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Hosting Provider</label><input disabled={!canManage} value={profile.ops_hosting_provider || ''} onChange={(e) => setProfile({ ...profile, ops_hosting_provider: e.target.value })} placeholder="e.g. Firebase + Railway / Neon" className="admin-input" /></div>
          <div><label className="admin-label">Hosting Region</label><input disabled={!canManage} value={profile.ops_hosting_region || ''} onChange={(e) => setProfile({ ...profile, ops_hosting_region: e.target.value })} placeholder="e.g. ap-south-1" className="admin-input" /></div>
          <div><label className="admin-label">Storefront Public URL</label><input disabled={!canManage} value={profile.ops_public_store_url || ''} onChange={(e) => setProfile({ ...profile, ops_public_store_url: e.target.value })} className="admin-input" /></div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          <div><label className="admin-label">Organization Overview</label><textarea disabled={!canManage} rows={3} value={profile.ops_org_overview || ''} onChange={(e) => setProfile({ ...profile, ops_org_overview: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Warli Art Heritage Notes</label><textarea disabled={!canManage} rows={3} value={profile.ops_warli_heritage_notes || ''} onChange={(e) => setProfile({ ...profile, ops_warli_heritage_notes: e.target.value })} className="admin-input" /></div>
          <div><label className="admin-label">Technical Specifications</label><textarea disabled={!canManage} rows={3} value={profile.ops_tech_stack_notes || ''} onChange={(e) => setProfile({ ...profile, ops_tech_stack_notes: e.target.value })} className="admin-input" /></div>
        </div>
      </form>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {canManage && (
          <form onSubmit={uploadDocument} className="admin-card p-6 space-y-3 h-fit">
            <h2 className="text-sm font-bold text-white">Add Project Document</h2>
            <div><label className="admin-label">Document Title</label><input required value={docForm.title} onChange={(e) => setDocForm({ ...docForm, title: e.target.value })} className="admin-input" /></div>
            <div>
              <label className="admin-label">Category</label>
              <select value={docForm.category} onChange={(e) => setDocForm({ ...docForm, category: e.target.value })} className="admin-input">
                {DOC_CATEGORIES.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}
              </select>
            </div>
            <div><label className="admin-label">Reference / Agreement / Quote #</label><input value={docForm.referenceInfo} onChange={(e) => setDocForm({ ...docForm, referenceInfo: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Summary</label><textarea rows={2} value={docForm.summary} onChange={(e) => setDocForm({ ...docForm, summary: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">External Link (optional)</label><input value={docForm.externalUrl} onChange={(e) => setDocForm({ ...docForm, externalUrl: e.target.value })} className="admin-input" /></div>
            <div>
              <label className="admin-label">Attach File (PDF / Doc / Sheet)</label>
              <input type="file" onChange={(e) => setDocFile(e.target.files?.[0] || null)} className="text-slate-300" />
            </div>
            {isSuperAdmin && (
              <label className="flex items-center gap-2 text-amber-300">
                <input type="checkbox" checked={docForm.confidential} onChange={(e) => setDocForm({ ...docForm, confidential: e.target.checked })} className="accent-amber-500" />
                Confidential (Super Admin only — pricing, agreements, domain/hosting)
              </label>
            )}
            <button type="submit" disabled={savingDoc} className="w-full admin-btn-primary flex items-center justify-center gap-1.5">
              <Upload className="w-3.5 h-3.5" /> {savingDoc ? 'Uploading…' : 'Save Document'}
            </button>
          </form>
        )}

        <div className={`${canManage ? 'lg:col-span-2' : 'lg:col-span-3'} space-y-3`}>
          {(documents || []).length === 0 && (
            <div className="admin-card p-6 text-slate-500">No project documents stored yet.</div>
          )}
          {(documents || []).map((doc) => (
            <div key={doc.id} className="admin-card p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="space-y-1">
                <div className="flex items-center gap-2">
                  <span className="font-bold text-white text-sm">{doc.title}</span>
                  <span className="px-2 py-0.5 rounded-full bg-slate-800 text-[10px] font-semibold text-amber-300">{humanize(doc.category)}</span>
                  {doc.confidential && <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-rose-950 text-rose-300 text-[10px] font-bold"><Lock className="w-3 h-3" /> Confidential</span>}
                </div>
                {doc.referenceInfo && <p className="text-slate-300">Ref: {doc.referenceInfo}</p>}
                {doc.summary && <p className="text-slate-400">{doc.summary}</p>}
                <p className="text-[10px] text-slate-500">By {doc.uploadedByEmail} · {formatDateTime(doc.updatedAt)}</p>
              </div>
              <div className="flex gap-2 shrink-0">
                {doc.storedFileName && (
                  <button onClick={() => downloadDoc(doc)} className="admin-btn-secondary py-1.5 px-3 flex items-center gap-1">
                    <Download className="w-3.5 h-3.5" /> File
                  </button>
                )}
                {doc.externalUrl && (
                  <a href={doc.externalUrl} target="_blank" rel="noreferrer" className="admin-btn-secondary py-1.5 px-3">Open Link</a>
                )}
                {canManage && (
                  <button onClick={() => removeDoc(doc)} className="p-1.5 text-slate-400 hover:text-rose-400" aria-label={`Delete ${doc.title}`}><Trash2 className="w-4 h-4" /></button>
                )}
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
