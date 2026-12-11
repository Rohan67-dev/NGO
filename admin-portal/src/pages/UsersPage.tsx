import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Search, UserPlus, X } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { AdminRole, AdminUser, AdminUserDetail, Page } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { toast } from '../store/useToastStore';
import { formatDate, formatDateTime, formatINR, humanize } from '../lib/format';
import { useAdminAuthStore } from '../store/useAdminAuthStore';

const ALL_ROLES: AdminRole[] = ['CUSTOMER', 'ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER', 'DISPATCHER'];

export const UsersPage: React.FC = () => {
  const { user: currentUser, hasPermission } = useAdminAuthStore();
  const isSuperAdmin = hasPermission('ROLES_MANAGE');

  const [query, setQuery] = useState('');
  const [searchDraft, setSearchDraft] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [activeFilter, setActiveFilter] = useState('');
  const [page, setPage] = useState(0);

  const [detailId, setDetailId] = useState<number | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [newForm, setNewForm] = useState({ firstName: '', lastName: '', email: '', phone: '', password: '', role: 'STAFF' as AdminRole });
  const [busy, setBusy] = useState(false);

  const { data: usersPage, isLoading, refetch } = useQuery<Page<AdminUser>>({
    queryKey: ['admin-users', query, roleFilter, activeFilter, page],
    queryFn: async () =>
      (await adminApi.get('/admin/users', {
        params: {
          query: query || undefined,
          role: roleFilter || undefined,
          active: activeFilter === '' ? undefined : activeFilter === 'true',
          page,
          size: 20,
        },
      })).data.data,
  });

  const { data: userDetail, refetch: refetchDetail } = useQuery<AdminUserDetail>({
    queryKey: ['admin-user-detail', detailId],
    queryFn: async () => (await adminApi.get(`/admin/users/${detailId}`)).data.data,
    enabled: detailId != null,
  });

  const toggleStatus = async (u: AdminUser) => {
    const next = !u.active;
    if (!confirm(`${next ? 'Activate' : 'Deactivate'} account ${u.email}?`)) return;
    try {
      await adminApi.put(`/admin/users/${u.id}/status`, { active: next });
      toast.success(next ? 'Account activated' : 'Account deactivated');
      refetch();
      if (detailId === u.id) refetchDetail();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const changeRole = async (u: AdminUser, role: AdminRole) => {
    try {
      await adminApi.put(`/admin/users/${u.id}/role`, { role });
      toast.success('Role updated');
      refetch();
      if (detailId === u.id) refetchDetail();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const createStaff = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      await adminApi.post('/admin/users', newForm);
      toast.success('Staff account created');
      setCreateOpen(false);
      setNewForm({ firstName: '', lastName: '', email: '', phone: '', password: '', role: 'STAFF' });
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white">User &amp; Role Management</h1>
          <p className="text-xs text-slate-400 mt-1">Manage customers, inspect order history, and administer staff access.</p>
        </div>
        {isSuperAdmin && (
          <button onClick={() => setCreateOpen(true)} className="admin-btn-primary flex items-center gap-1.5">
            <UserPlus className="w-4 h-4" /> Add Staff / Admin
          </button>
        )}
      </div>

      <div className="flex flex-col sm:flex-row gap-3 text-xs">
        <form onSubmit={(e) => { e.preventDefault(); setQuery(searchDraft.trim()); setPage(0); }} className="relative flex-1">
          <input value={searchDraft} onChange={(e) => setSearchDraft(e.target.value)} placeholder="Search name, email or phone…" className="admin-input pl-8" />
          <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-3" />
        </form>
        <select value={roleFilter} onChange={(e) => { setRoleFilter(e.target.value); setPage(0); }} className="admin-input sm:w-44">
          <option value="">All roles</option>
          {ALL_ROLES.map((r) => <option key={r} value={r}>{humanize(r)}</option>)}
        </select>
        <select value={activeFilter} onChange={(e) => { setActiveFilter(e.target.value); setPage(0); }} className="admin-input sm:w-36">
          <option value="">All statuses</option>
          <option value="true">Active</option>
          <option value="false">Inactive</option>
        </select>
      </div>

      {isLoading ? <LoadingSpinner /> : (
        <div className="admin-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs text-slate-300">
              <thead className="bg-slate-950/70 text-[10px] uppercase text-slate-500">
                <tr>
                  <th className="p-3">User</th>
                  <th className="p-3">Role</th>
                  <th className="p-3">Status</th>
                  <th className="p-3">Joined</th>
                  <th className="p-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/80">
                {(usersPage?.content || []).map((u) => {
                  const isSelf = u.id === currentUser?.id;
                  const canToggle = !isSelf && (isSuperAdmin || u.role === 'CUSTOMER');
                  return (
                    <tr key={u.id}>
                      <td className="p-3">
                        <p className="font-semibold text-white">{u.firstName} {u.lastName}</p>
                        <p className="text-[11px] text-slate-400">{u.email}</p>
                      </td>
                      <td className="p-3">
                        {isSuperAdmin && !isSelf ? (
                          <select
                            value={u.role}
                            onChange={(e) => changeRole(u, e.target.value as AdminRole)}
                            className="bg-slate-950 border border-slate-700 rounded-lg px-2 py-1 text-[11px]"
                            aria-label={`Role for ${u.email}`}
                          >
                            {ALL_ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
                          </select>
                        ) : (
                          <span className="px-2 py-0.5 rounded-full bg-slate-800 text-[10px] font-bold">{u.role}</span>
                        )}
                      </td>
                      <td className="p-3">
                        <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${u.active ? 'bg-emerald-950 text-emerald-300' : 'bg-rose-950 text-rose-300'}`}>
                          {u.active ? 'Active' : 'Inactive'}
                        </span>
                      </td>
                      <td className="p-3 text-[11px]">{formatDate(u.createdAt)}</td>
                      <td className="p-3 text-right space-x-2">
                        <button onClick={() => setDetailId(u.id)} className="admin-btn-secondary py-1 px-2.5">Profile</button>
                        {canToggle && (
                          <button onClick={() => toggleStatus(u)} className="admin-btn-secondary py-1 px-2.5">
                            {u.active ? 'Deactivate' : 'Activate'}
                          </button>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}
      <Pagination page={page} totalPages={usersPage?.totalPages ?? 0} onPageChange={setPage} />

      {detailId != null && userDetail && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-700 rounded-2xl max-w-xl w-full max-h-[85vh] overflow-y-auto p-6 space-y-4 text-xs">
            <div className="flex justify-between items-start">
              <div>
                <h2 className="text-base font-bold text-white">{userDetail.user.firstName} {userDetail.user.lastName}</h2>
                <p className="text-slate-400">{userDetail.user.email} · {userDetail.user.role}</p>
              </div>
              <button onClick={() => setDetailId(null)} className="text-slate-400 hover:text-white"><X className="w-5 h-5" /></button>
            </div>
            <div className="grid grid-cols-3 gap-3">
              <div className="p-3 rounded-xl bg-slate-950 border border-slate-800"><p className="text-slate-500">Orders</p><p className="text-lg font-bold text-white">{userDetail.orderCount}</p></div>
              <div className="p-3 rounded-xl bg-slate-950 border border-slate-800"><p className="text-slate-500">Lifetime Spend</p><p className="text-lg font-bold text-emerald-400">{formatINR(userDetail.totalSpent, 0)}</p></div>
              <div className="p-3 rounded-xl bg-slate-950 border border-slate-800"><p className="text-slate-500">Last Login</p><p className="text-[11px] font-semibold text-white mt-1">{formatDateTime(userDetail.lastLoginAt)}</p></div>
            </div>
            <div className="space-y-2">
              <h3 className="font-bold text-white">Order History</h3>
              {userDetail.orders.length === 0 ? <p className="text-slate-500">No orders placed.</p> : userDetail.orders.map((o) => (
                <div key={o.id} className="p-3 rounded-xl bg-slate-950 border border-slate-800 flex justify-between">
                  <div>
                    <p className="font-semibold text-white">{o.orderNumber}</p>
                    <p className="text-[10px] text-slate-400">{formatDate(o.createdAt)} · {humanize(o.orderStatus)}</p>
                  </div>
                  <span className="font-bold text-emerald-400">{formatINR(o.totalAmount)}</span>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {createOpen && isSuperAdmin && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <form onSubmit={createStaff} className="bg-slate-900 border border-slate-700 rounded-2xl max-w-md w-full p-6 space-y-4 text-xs">
            <div className="flex justify-between items-center">
              <h2 className="text-base font-bold text-white">Create Staff / Administrator</h2>
              <button type="button" onClick={() => setCreateOpen(false)} className="text-slate-400 hover:text-white"><X className="w-4 h-4" /></button>
            </div>
            <div className="grid grid-cols-2 gap-3">
              <div><label className="admin-label">First Name</label><input required value={newForm.firstName} onChange={(e) => setNewForm({ ...newForm, firstName: e.target.value })} className="admin-input" /></div>
              <div><label className="admin-label">Last Name</label><input required value={newForm.lastName} onChange={(e) => setNewForm({ ...newForm, lastName: e.target.value })} className="admin-input" /></div>
            </div>
            <div><label className="admin-label">Email</label><input required type="email" value={newForm.email} onChange={(e) => setNewForm({ ...newForm, email: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Phone</label><input value={newForm.phone} onChange={(e) => setNewForm({ ...newForm, phone: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Initial Password (min 8 chars)</label><input required minLength={8} type="password" value={newForm.password} onChange={(e) => setNewForm({ ...newForm, password: e.target.value })} className="admin-input" /></div>
            <div>
              <label className="admin-label">Assigned Role</label>
              <select value={newForm.role} onChange={(e) => setNewForm({ ...newForm, role: e.target.value as AdminRole })} className="admin-input">
                {ALL_ROLES.filter((r) => r !== 'CUSTOMER').map((r) => <option key={r} value={r}>{r}</option>)}
              </select>
            </div>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setCreateOpen(false)} className="admin-btn-secondary">Cancel</button>
              <button type="submit" disabled={busy} className="admin-btn-primary">{busy ? 'Creating…' : 'Create Account'}</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
