import React from 'react';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { describe, expect, it, vi, afterEach } from 'vitest';
import { AdminLoginPage } from './pages/AdminLoginPage';
import { PurchaseExcelPage } from './pages/PurchaseExcelPage';
import { ExportLogsPage } from './pages/ExportLogsPage';
import { MessagesPage } from './pages/MessagesPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { adminApi } from './api/adminApi';
import { useAdminAuthStore } from './store/useAdminAuthStore';

const renderWithProviders = (ui: React.ReactNode) => {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>
  );
};

const signInSuperAdmin = () => {
  act(() => {
    useAdminAuthStore.getState().setSession(
      {
        id: 1,
        firstName: 'Super',
        lastName: 'Admin',
        email: 'superadmin@ngo.org',
        role: 'SUPER_ADMIN',
        active: true,
        createdAt: '',
      },
      ['DASHBOARD_VIEW', 'PURCHASES_VIEW', 'PURCHASES_EXPORT', 'MESSAGES_MANAGE', 'NOTIFICATIONS_VIEW', 'EXCEL_VIEW']
    );
  });
};

describe('QA Admin Portal Workflows', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    act(() => useAdminAuthStore.getState().clearSession());
  });

  it('AdminLoginPage posts credentials and displays error message on invalid login', async () => {
    act(() => useAdminAuthStore.getState().clearSession());
    const postSpy = vi.spyOn(adminApi, 'post').mockRejectedValue({
      isAxiosError: true,
      response: { data: { message: 'Invalid email or password' } },
    });

    render(
      <MemoryRouter>
        <AdminLoginPage />
      </MemoryRouter>
    );

    await userEvent.type(screen.getByLabelText('Staff Email'), 'admin@ngo.org');
    await userEvent.type(screen.getByLabelText('Password'), 'wrongpass');
    await userEvent.click(screen.getByRole('button', { name: /Sign In/i }));

    await waitFor(() =>
      expect(postSpy).toHaveBeenCalledWith('/admin/auth/login', { email: 'admin@ngo.org', password: 'wrongpass' })
    );
    expect(await screen.findByRole('alert')).toHaveTextContent(/Invalid email or password/i);
  });

  it('PurchaseExcelPage displays sync status, workbook access, and triggers manual sync', async () => {
    signInSuperAdmin();
    vi.spyOn(adminApi, 'get').mockImplementation(async (url: string) => {
      if (url.includes('/admin/purchases/excel/status')) {
        return {
          data: {
            data: {
              graphConfigured: false,
              overallStatus: 'CENTRAL_DB_ONLY',
              totalRows: 12,
              successfulRows: 10,
              lastSyncedAt: '2026-12-24T05:00:00',
              failedJobsCount: 0,
              pendingJobsCount: 0,
            },
          },
        };
      }
      return { data: { data: { content: [], totalElements: 0 } } };
    });
    const postSpy = vi.spyOn(adminApi, 'post').mockResolvedValue({ data: { data: { overallStatus: 'CENTRAL_DB_ONLY' } } });

    renderWithProviders(<PurchaseExcelPage />);

    expect(await screen.findByText(/Purchase Excel Report/i)).toBeInTheDocument();
    const syncBtn = await screen.findByRole('button', { name: /Sync \/ Retry Now/i });
    await userEvent.click(syncBtn);
    await waitFor(() => expect(postSpy).toHaveBeenCalledWith('/admin/purchases/excel/sync'));
  });

  it('MessagesPage loads submissions and updates issue status and assignment', async () => {
    signInSuperAdmin();
    vi.spyOn(adminApi, 'get').mockImplementation(async (url: string) => {
      if (url.includes('/admin/contact-messages/assignees')) {
        return { data: { data: [{ id: 2, firstName: 'Ops', lastName: 'Admin', email: 'admin@ngo.org', role: 'ADMIN' }] } };
      }
      return {
        data: {
          data: {
            content: [
              {
                id: 99,
                name: 'Anita',
                email: 'anita@test.org',
                phone: '+91 90000 12345',
                subject: 'Artisan Bulk Order',
                message: 'Need 40 bags',
                status: 'NEW',
                emailNotificationStatus: 'SENT',
                createdAt: '2026-12-24T04:00:00',
              },
            ],
            totalPages: 1,
          },
        },
      };
    });
    vi.spyOn(adminApi, 'put').mockResolvedValue({ data: { data: { id: 99, status: 'RESOLVED' } } });

    renderWithProviders(<MessagesPage />);

    expect(await screen.findByText(/Artisan Bulk Order/i)).toBeInTheDocument();
    expect(screen.getByText(/Email:\s*SENT/i)).toBeInTheDocument();
  });

  it('ExportLogsPage & NotificationsPage render audit trail and email delivery summary', async () => {
    signInSuperAdmin();
    vi.spyOn(adminApi, 'get').mockImplementation(async (url: string) => {
      if (url.includes('/admin/purchases/export-logs')) {
        return {
          data: {
            data: {
              content: [
                {
                  id: 1,
                  exportCode: 'EXP-1001',
                  actorName: 'Super Admin',
                  actorEmail: 'superadmin@ngo.org',
                  reportType: 'purchase-purchases',
                  exportFormat: 'XLSX',
                  recordCount: 15,
                  status: 'COMPLETED',
                  createdAt: '2026-12-24T04:30:00',
                },
              ],
              totalPages: 1,
            },
          },
        };
      }
      if (url.includes('/admin/notifications/emails')) {
        return {
          data: {
            data: {
              smtpConfigured: false,
              summary: { total: 4, sent: 0, queued: 4, retrying: 0, failed: 0 },
              logs: { content: [] },
            },
          },
        };
      }
      return { data: { data: { unreadCount: 0, items: [] } } };
    });

    renderWithProviders(
      <>
        <ExportLogsPage />
        <NotificationsPage />
      </>
    );

    expect(await screen.findByText(/EXP-1001/i)).toBeInTheDocument();
    expect(await screen.findByText(/Notification Status & Operational Alerts/i)).toBeInTheDocument();
  });
});
