import React, { useState } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Bell, ChevronDown, LogOut, Menu, Settings, ShieldCheck, X
} from 'lucide-react';
import { ADMIN_NAV_ITEMS, AdminNavItem } from '../config/permissions';
import { useAdminAuthStore } from '../store/useAdminAuthStore';
import { adminApi } from '../api/adminApi';
import { AdminNotification } from '../types';
import { humanize } from '../lib/format';

const SECTIONS: AdminNavItem['section'][] = [
  'Operations',
  'Purchases & Reporting',
  'Catalog & Stock',
  'NGO Impact & Comms',
  'Website Operations',
  'Governance',
];

export const AdminShell: React.FC = () => {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, hasPermission, logout } = useAdminAuthStore();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [profileMenuOpen, setProfileMenuOpen] = useState(false);

  const visibleItems = ADMIN_NAV_ITEMS.filter((item) => hasPermission(item.permission));

  const { data: notifData } = useQuery<{ unreadCount: number; items: AdminNotification[] }>({
    queryKey: ['admin-notifications-badge'],
    queryFn: async () => (await adminApi.get('/admin/notifications')).data.data,
    refetchInterval: 60_000,
  });

  const handleLogout = async () => {
    await logout();
    navigate('/login', { replace: true });
  };

  const renderSidebarLinks = (onNavigate?: () => void) => (
    <div className="space-y-5">
      {SECTIONS.map((section) => {
        const items = visibleItems.filter((i) => i.section === section);
        if (items.length === 0) return null;
        return (
          <div key={section} className="space-y-1">
            <p className="px-3 text-[10px] font-bold uppercase tracking-wider text-slate-500">{section}</p>
            {items.map((item) => {
              const Icon = item.icon;
              const isActive = item.path === '/' ? location.pathname === '/' : location.pathname.startsWith(item.path);
              return (
                <Link
                  key={item.path}
                  to={item.path}
                  onClick={onNavigate}
                  aria-current={isActive ? 'page' : undefined}
                  className={`flex items-center gap-3 px-3 py-2 rounded-xl text-xs font-semibold transition-colors ${
                    isActive
                      ? 'bg-amber-500/15 text-amber-300 border border-amber-500/30'
                      : 'text-slate-400 hover:bg-slate-900 hover:text-slate-100'
                  }`}
                >
                  <Icon className="w-4 h-4 shrink-0" />
                  <span>{item.label}</span>
                </Link>
              );
            })}
          </div>
        );
      })}
    </div>
  );

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex">
      {/* Desktop Sidebar */}
      <aside className="hidden lg:flex w-64 bg-slate-900/95 border-r border-slate-800 flex-col justify-between p-5 shrink-0">
        <div className="space-y-6">
          <Link to="/" className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-xl bg-amber-500 text-slate-950 flex items-center justify-center shadow-md">
              <ShieldCheck className="w-5 h-5" />
            </div>
            <div>
              <p className="font-heading font-bold text-sm text-white leading-tight">WARLI HERITAGE</p>
              <p className="text-[10px] uppercase tracking-widest text-amber-400 font-bold">Admin Console</p>
            </div>
          </Link>

          <nav aria-label="Admin navigation">{renderSidebarLinks()}</nav>
        </div>

        <div className="pt-4 border-t border-slate-800 space-y-2 text-xs">
          <div className="px-2">
            <p className="font-semibold text-white truncate">{user?.firstName} {user?.lastName}</p>
            <p className="text-[10px] text-amber-400 font-bold uppercase tracking-wider">{humanize(user?.role)}</p>
          </div>
          <button
            onClick={handleLogout}
            className="w-full flex items-center gap-2 px-3 py-2 rounded-xl text-slate-400 hover:text-rose-300 hover:bg-rose-950/30 transition-colors"
          >
            <LogOut className="w-4 h-4" />
            <span>Sign out</span>
          </button>
        </div>
      </aside>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 lg:hidden flex">
          <div className="fixed inset-0 bg-black/70" onClick={() => setMobileOpen(false)} />
          <aside className="relative w-72 max-w-[85vw] bg-slate-900 border-r border-slate-800 p-5 flex flex-col justify-between overflow-y-auto">
            <div className="space-y-5">
              <div className="flex items-center justify-between">
                <span className="font-heading font-bold text-sm text-white">WARLI HERITAGE ADMIN</span>
                <button onClick={() => setMobileOpen(false)} className="text-slate-400 hover:text-white" aria-label="Close menu">
                  <X className="w-5 h-5" />
                </button>
              </div>
              <nav aria-label="Mobile admin navigation">{renderSidebarLinks(() => setMobileOpen(false))}</nav>
            </div>
            <button
              onClick={handleLogout}
              className="mt-6 flex items-center gap-2 px-3 py-2 rounded-xl text-xs text-rose-300 bg-rose-950/40"
            >
              <LogOut className="w-4 h-4" />
              <span>Sign out</span>
            </button>
          </aside>
        </div>
      )}

      {/* Main Column */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="sticky top-0 z-30 h-16 bg-slate-900/90 backdrop-blur border-b border-slate-800 px-4 sm:px-8 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <button
              onClick={() => setMobileOpen(true)}
              className="lg:hidden p-2 rounded-xl bg-slate-800 text-slate-300 hover:text-white"
              aria-label="Open menu"
            >
              <Menu className="w-5 h-5" />
            </button>
            <div className="hidden sm:block">
              <p className="text-xs font-semibold text-slate-300">AASHA Foundation &bull; Operations &amp; Impact Control</p>
            </div>
          </div>

          <div className="flex items-center gap-3">
            <Link
              to="/notifications"
              className="relative p-2 rounded-xl bg-slate-800/80 hover:bg-slate-800 text-slate-300 hover:text-white transition-colors"
              aria-label="Notifications"
            >
              <Bell className="w-4 h-4" />
              {(notifData?.unreadCount ?? 0) > 0 && (
                <span className="absolute -top-1 -right-1 bg-amber-500 text-slate-950 text-[10px] font-extrabold min-w-[18px] h-[18px] px-1 rounded-full flex items-center justify-center">
                  {notifData?.unreadCount}
                </span>
              )}
            </Link>

            <div className="relative">
              <button
                onClick={() => setProfileMenuOpen((v) => !v)}
                className="flex items-center gap-2 px-3 py-1.5 rounded-xl bg-slate-800/80 hover:bg-slate-800 border border-slate-700/70 text-xs"
              >
                <span className="font-semibold text-white">{user?.firstName}</span>
                <span className="hidden sm:inline text-[10px] px-2 py-0.5 rounded-full bg-amber-500/15 text-amber-300 font-bold uppercase">
                  {user?.role}
                </span>
                <ChevronDown className="w-3.5 h-3.5 text-slate-400" />
              </button>

              {profileMenuOpen && (
                <div className="absolute right-0 mt-2 w-52 bg-slate-900 border border-slate-700 rounded-2xl shadow-xl p-2 text-xs space-y-1 z-40">
                  <div className="px-3 py-2 border-b border-slate-800">
                    <p className="font-semibold text-white truncate">{user?.email}</p>
                    <p className="text-[10px] text-slate-400">{humanize(user?.role)}</p>
                  </div>
                  <Link
                    to="/settings"
                    onClick={() => setProfileMenuOpen(false)}
                    className="flex items-center gap-2 px-3 py-2 rounded-xl text-slate-300 hover:bg-slate-800 hover:text-white"
                  >
                    <Settings className="w-3.5 h-3.5" /> Profile &amp; Settings
                  </Link>
                  <button
                    onClick={handleLogout}
                    className="w-full flex items-center gap-2 px-3 py-2 rounded-xl text-rose-300 hover:bg-rose-950/50"
                  >
                    <LogOut className="w-3.5 h-3.5" /> Sign out
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-8 overflow-y-auto">
          <div className="max-w-7xl mx-auto">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
};
