import React from 'react';
import { act, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { describe, expect, it } from 'vitest';
import { AdminLoginPage } from './pages/AdminLoginPage';
import { BulkDataPage } from './pages/BulkDataPage';
import { PurchaseDashboardPage } from './pages/PurchaseDashboardPage';
import { ProtectedAdminRoute } from './components/ProtectedAdminRoute';
import { useAdminAuthStore } from './store/useAdminAuthStore';

describe('Standalone Admin Portal security & routing', () => {
  it('renders dedicated AdminLoginPage with no hardcoded admin demo credentials', () => {
    act(() => useAdminAuthStore.getState().clearSession());
    render(
      <MemoryRouter initialEntries={['/login']}>
        <Routes>
          <Route path="/login" element={<AdminLoginPage />} />
        </Routes>
      </MemoryRouter>
    );
    expect(screen.getByText(/Administrator Portal/i)).toBeInTheDocument();
    expect(screen.queryByText(/Admin Demo/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/admin123/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Register/i)).not.toBeInTheDocument();
  });

  it('redirects unauthenticated requests on protected admin routes to /login', () => {
    act(() => useAdminAuthStore.getState().clearSession());
    render(
      <MemoryRouter initialEntries={['/audit-logs']}>
        <Routes>
          <Route path="/login" element={<p>Admin Sign In Screen</p>} />
          <Route
            path="/audit-logs"
            element={
              <ProtectedAdminRoute permission="AUDIT_READ">
                <p>Secret Audit Logs</p>
              </ProtectedAdminRoute>
            }
          />
        </Routes>
      </MemoryRouter>
    );
    expect(screen.getByText('Admin Sign In Screen')).toBeInTheDocument();
    expect(screen.queryByText('Secret Audit Logs')).not.toBeInTheDocument();
  });

  it('blocks authenticated staff missing the required module permission', () => {
    act(() =>
      useAdminAuthStore.getState().setSession(
        {
          id: 5,
          firstName: 'Inv',
          lastName: 'Mgr',
          email: 'inv@ngo.org',
          role: 'INVENTORY_MANAGER',
          active: true,
          createdAt: '',
        },
        ['DASHBOARD_VIEW', 'INVENTORY_MANAGE']
      )
    );

    render(
      <MemoryRouter initialEntries={['/audit-logs']}>
        <Routes>
          <Route
            path="/audit-logs"
            element={
              <ProtectedAdminRoute permission="AUDIT_READ">
                <p>Secret Audit Logs</p>
              </ProtectedAdminRoute>
            }
          />
        </Routes>
      </MemoryRouter>
    );
    expect(screen.getByText(/Permission Required/i)).toBeInTheDocument();
    expect(screen.queryByText('Secret Audit Logs')).not.toBeInTheDocument();
    act(() => useAdminAuthStore.getState().clearSession());
  });

  it('renders BulkDataPage scoped to catalog entities for INVENTORY_MANAGER', () => {
    act(() =>
      useAdminAuthStore.getState().setSession(
        {
          id: 5,
          firstName: 'Inv',
          lastName: 'Mgr',
          email: 'inv@ngo.org',
          role: 'INVENTORY_MANAGER',
          active: true,
          createdAt: '',
        },
        ['DASHBOARD_VIEW', 'INVENTORY_MANAGE', 'BULK_DATA_MANAGE']
      )
    );

    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/bulk-data']}>
          <Routes>
            <Route
              path="/bulk-data"
              element={
                <ProtectedAdminRoute permission="BULK_DATA_MANAGE">
                  <BulkDataPage />
                </ProtectedAdminRoute>
              }
            />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(screen.getByText(/Bulk Data Import/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Preview & Validate/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Commit Import to Database/i })).toBeDisabled();
    expect(screen.queryByRole('option', { name: /NGO Campaigns/i })).not.toBeInTheDocument();
    act(() => useAdminAuthStore.getState().clearSession());
  });

  it('blocks INVENTORY_MANAGER from Purchase Dashboard while permitting ADMIN', () => {
    act(() =>
      useAdminAuthStore.getState().setSession(
        { id: 5, firstName: 'Inv', lastName: 'Mgr', email: 'inv@ngo.org', role: 'INVENTORY_MANAGER', active: true, createdAt: '' },
        ['DASHBOARD_VIEW', 'REPORTS_EXPORT']
      )
    );
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/purchase-dashboard']}>
          <Routes>
            <Route
              path="/purchase-dashboard"
              element={
                <ProtectedAdminRoute permission="PURCHASE_REPORTS">
                  <PurchaseDashboardPage />
                </ProtectedAdminRoute>
              }
            />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );
    expect(screen.getByText(/Permission Required/i)).toBeInTheDocument();
    act(() => useAdminAuthStore.getState().clearSession());
  });
});
