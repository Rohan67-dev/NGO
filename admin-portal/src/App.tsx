import React, { useEffect } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { useAdminAuthStore } from './store/useAdminAuthStore';
import { ProtectedAdminRoute } from './components/ProtectedAdminRoute';
import { Toaster } from './components/Toaster';
import { AdminShell } from './layouts/AdminShell';
import { AdminLoginPage } from './pages/AdminLoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { ProductsPage } from './pages/ProductsPage';
import { CategoriesPage } from './pages/CategoriesPage';
import { InventoryPage } from './pages/InventoryPage';
import { OrdersPage } from './pages/OrdersPage';
import { PaymentsPage } from './pages/PaymentsPage';
import { UsersPage } from './pages/UsersPage';
import { CampaignsPage } from './pages/CampaignsPage';
import { ImpactPage } from './pages/ImpactPage';
import { StoriesPage } from './pages/StoriesPage';
import { AnnouncementsPage } from './pages/AnnouncementsPage';
import { MessagesPage } from './pages/MessagesPage';
import { ReportsPage } from './pages/ReportsPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { AuditLogsPage } from './pages/AuditLogsPage';
import { SettingsPage } from './pages/SettingsPage';
import { WebsiteOperationsPage } from './pages/WebsiteOperationsPage';
import { BulkDataPage } from './pages/BulkDataPage';
import { PurchaseDashboardPage } from './pages/PurchaseDashboardPage';
import { PurchaseExcelPage } from './pages/PurchaseExcelPage';
import { PurchaseHistoryPage } from './pages/PurchaseHistoryPage';
import { ExportLogsPage } from './pages/ExportLogsPage';

export const adminQueryClient = new QueryClient({
  defaultOptions: {
    queries: {
      refetchOnWindowFocus: false,
      retry: 1,
    },
  },
});

export const App: React.FC = () => {
  const bootstrap = useAdminAuthStore((s) => s.bootstrap);

  useEffect(() => {
    bootstrap();
  }, [bootstrap]);

  return (
    <QueryClientProvider client={adminQueryClient}>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<AdminLoginPage />} />
          <Route
            element={
              <ProtectedAdminRoute>
                <AdminShell />
              </ProtectedAdminRoute>
            }
          >
            <Route path="/" element={<ProtectedAdminRoute permission="DASHBOARD_VIEW"><DashboardPage /></ProtectedAdminRoute>} />
            <Route path="/products" element={<ProtectedAdminRoute permission="PRODUCTS_READ"><ProductsPage /></ProtectedAdminRoute>} />
            <Route path="/categories" element={<ProtectedAdminRoute permission="CATEGORIES_READ"><CategoriesPage /></ProtectedAdminRoute>} />
            <Route path="/inventory" element={<ProtectedAdminRoute permission="INVENTORY_MANAGE"><InventoryPage /></ProtectedAdminRoute>} />
            <Route path="/orders" element={<ProtectedAdminRoute permission="ORDERS_READ"><OrdersPage /></ProtectedAdminRoute>} />
            <Route path="/payments" element={<ProtectedAdminRoute permission="PAYMENTS_READ"><PaymentsPage /></ProtectedAdminRoute>} />
            <Route path="/users" element={<ProtectedAdminRoute permission="USERS_READ"><UsersPage /></ProtectedAdminRoute>} />
            <Route path="/campaigns" element={<ProtectedAdminRoute permission="CAMPAIGNS_MANAGE"><CampaignsPage /></ProtectedAdminRoute>} />
            <Route path="/impact" element={<ProtectedAdminRoute permission="IMPACT_MANAGE"><ImpactPage /></ProtectedAdminRoute>} />
            <Route path="/stories" element={<ProtectedAdminRoute permission="STORIES_MANAGE"><StoriesPage /></ProtectedAdminRoute>} />
            <Route path="/announcements" element={<ProtectedAdminRoute permission="ANNOUNCEMENTS_MANAGE"><AnnouncementsPage /></ProtectedAdminRoute>} />
            <Route path="/messages" element={<ProtectedAdminRoute permission="MESSAGES_MANAGE"><MessagesPage /></ProtectedAdminRoute>} />
            <Route path="/reports" element={<ProtectedAdminRoute permission="REPORTS_EXPORT"><ReportsPage /></ProtectedAdminRoute>} />
            <Route path="/purchase-dashboard" element={<ProtectedAdminRoute permission="PURCHASE_REPORTS"><PurchaseDashboardPage /></ProtectedAdminRoute>} />
            <Route path="/purchase-excel" element={<ProtectedAdminRoute permission="PURCHASE_REPORTS"><PurchaseExcelPage /></ProtectedAdminRoute>} />
            <Route path="/purchase-history" element={<ProtectedAdminRoute permission="PURCHASE_REPORTS"><PurchaseHistoryPage /></ProtectedAdminRoute>} />
            <Route path="/export-logs" element={<ProtectedAdminRoute permission="REPORTS_EXPORT"><ExportLogsPage /></ProtectedAdminRoute>} />
            <Route path="/bulk-data" element={<ProtectedAdminRoute permission="BULK_DATA_MANAGE"><BulkDataPage /></ProtectedAdminRoute>} />
            <Route path="/notifications" element={<ProtectedAdminRoute permission="NOTIFICATIONS_VIEW"><NotificationsPage /></ProtectedAdminRoute>} />
            <Route path="/operations" element={<ProtectedAdminRoute permission="OPERATIONS_VIEW"><WebsiteOperationsPage /></ProtectedAdminRoute>} />
            <Route path="/audit-logs" element={<ProtectedAdminRoute permission="AUDIT_READ"><AuditLogsPage /></ProtectedAdminRoute>} />
            <Route path="/settings" element={<ProtectedAdminRoute permission="DASHBOARD_VIEW"><SettingsPage /></ProtectedAdminRoute>} />
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
        <Toaster />
      </BrowserRouter>
    </QueryClientProvider>
  );
};

export default App;
