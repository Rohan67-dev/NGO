import {
  LayoutDashboard, ShoppingBag, FolderTree, Boxes, ShoppingCart, CreditCard,
  Users, Megaphone, Sparkles, BookOpen, Bell, Inbox, BarChart3, ShieldAlert, Settings, Wrench, Database
} from 'lucide-react';
import type { LucideIcon } from 'lucide-react';

export interface AdminNavItem {
  label: string;
  path: string;
  icon: LucideIcon;
  permission: string;
  section: 'Operations' | 'Catalog & Stock' | 'NGO Impact & Comms' | 'Website Operations' | 'Governance';
}

export const ADMIN_NAV_ITEMS: AdminNavItem[] = [
  { label: 'Dashboard', path: '/', icon: LayoutDashboard, permission: 'DASHBOARD_VIEW', section: 'Operations' },
  { label: 'Orders', path: '/orders', icon: ShoppingCart, permission: 'ORDERS_READ', section: 'Operations' },
  { label: 'Payments', path: '/payments', icon: CreditCard, permission: 'PAYMENTS_READ', section: 'Operations' },
  { label: 'Notifications', path: '/notifications', icon: Bell, permission: 'NOTIFICATIONS_VIEW', section: 'Operations' },

  { label: 'Products', path: '/products', icon: ShoppingBag, permission: 'PRODUCTS_READ', section: 'Catalog & Stock' },
  { label: 'Categories', path: '/categories', icon: FolderTree, permission: 'CATEGORIES_READ', section: 'Catalog & Stock' },
  { label: 'Inventory', path: '/inventory', icon: Boxes, permission: 'INVENTORY_MANAGE', section: 'Catalog & Stock' },
  { label: 'Bulk Import & Export', path: '/bulk-data', icon: Database, permission: 'BULK_DATA_MANAGE', section: 'Catalog & Stock' },

  { label: 'Campaigns', path: '/campaigns', icon: Megaphone, permission: 'CAMPAIGNS_MANAGE', section: 'NGO Impact & Comms' },
  { label: 'Impact & Projects', path: '/impact', icon: Sparkles, permission: 'IMPACT_MANAGE', section: 'NGO Impact & Comms' },
  { label: 'Impact Stories', path: '/stories', icon: BookOpen, permission: 'STORIES_MANAGE', section: 'NGO Impact & Comms' },
  { label: 'Announcements', path: '/announcements', icon: Bell, permission: 'ANNOUNCEMENTS_MANAGE', section: 'NGO Impact & Comms' },
  { label: 'Contact Messages', path: '/messages', icon: Inbox, permission: 'MESSAGES_MANAGE', section: 'NGO Impact & Comms' },

  { label: 'Website Ops & Maint.', path: '/operations', icon: Wrench, permission: 'OPERATIONS_VIEW', section: 'Website Operations' },

  { label: 'Users & Roles', path: '/users', icon: Users, permission: 'USERS_READ', section: 'Governance' },
  { label: 'Reports & Export', path: '/reports', icon: BarChart3, permission: 'REPORTS_EXPORT', section: 'Governance' },
  { label: 'Audit Logs', path: '/audit-logs', icon: ShieldAlert, permission: 'AUDIT_READ', section: 'Governance' },
  { label: 'Settings', path: '/settings', icon: Settings, permission: 'DASHBOARD_VIEW', section: 'Governance' },
];
