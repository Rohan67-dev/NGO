export type AdminRole = 'CUSTOMER' | 'ADMIN' | 'SUPER_ADMIN' | 'STAFF' | 'INVENTORY_MANAGER' | 'DISPATCHER';

export interface AdminUser {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  phone?: string;
  role: AdminRole;
  active: boolean;
  createdAt: string;
}

export interface AdminAuthSession {
  user: AdminUser;
  permissions: string[];
  expiresAt?: string;
}

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export type ProductStatus = 'ACTIVE' | 'INACTIVE' | 'OUT_OF_STOCK';

export interface Category {
  id: number;
  name: string;
  slug: string;
  description: string;
  imageUrl?: string;
  active: boolean;
  productCount?: number;
}

export interface Product {
  id: number;
  name: string;
  slug: string;
  description: string;
  shortDescription?: string;
  price: number;
  discountPrice?: number | null;
  sku: string;
  stockQuantity: number;
  categoryId: number;
  categoryName: string;
  categorySlug: string;
  impactDescription?: string;
  impactAmount?: number;
  status: ProductStatus;
  featured: boolean;
  imageUrls: string[];
  sourceSerialNo?: string | null;
  brand?: string | null;
  manufacturer?: string | null;
  hsnCode?: string | null;
  gstRate?: number | null;
  material?: string | null;
  dimensions?: string | null;
  colour?: string | null;
  listingStatus?: string | null;
  extraAttributes?: Record<string, string> | null;
  createdAt: string;
}

export interface CatalogueImportResult {
  dryRun: boolean;
  totalRows: number;
  created: number;
  updated: number;
  failed: number;
  createdCategories: string[];
  extraColumns: string[];
  errors: { row: number; sku?: string; message: string }[];
  warnings: { row: number; sku?: string; message: string }[];
}

export interface InventoryMovement {
  id: number;
  productId: number;
  productName: string;
  productSku: string;
  previousStock: number;
  changeAmount: number;
  newStock: number;
  reason: string;
  note?: string;
  performedByEmail: string;
  createdAt: string;
}

export type OrderStatus =
  | 'PENDING'
  | 'CONFIRMED'
  | 'PROCESSING'
  | 'PACKED'
  | 'SHIPPED'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'CANCELLED'
  | 'REFUNDED';

export type PaymentStatus = 'PENDING' | 'PAID' | 'FAILED' | 'REFUNDED';

export interface OrderItem {
  id: number;
  productId: number;
  productName: string;
  productSku: string;
  imageUrl?: string;
  quantity: number;
  unitPrice: number;
  totalPrice: number;
}

export interface Order {
  id: number;
  orderNumber: string;
  userId: number;
  customerName: string;
  customerEmail: string;
  customerPhone?: string;
  subtotal: number;
  discountAmount: number;
  shippingAmount: number;
  taxAmount: number;
  totalAmount: number;
  paymentStatus: PaymentStatus;
  orderStatus: OrderStatus;
  shippingAddressSnapshot: string;
  trackingNumber?: string;
  shippingCarrier?: string;
  items: OrderItem[];
  razorpayOrderId?: string;
  allowedNextStatuses: OrderStatus[];
  createdAt: string;
  updatedAt?: string;
}

export interface AdminPayment {
  id: number;
  orderId: number;
  orderNumber: string;
  customerName: string;
  customerEmail: string;
  paymentGateway: string;
  razorpayOrderId?: string;
  razorpayPaymentId?: string;
  amount: number;
  currency: string;
  status: 'PENDING' | 'SUCCESS' | 'FAILED' | 'REFUNDED';
  orderStatus: OrderStatus;
  paymentMethod?: string;
  createdAt: string;
  updatedAt?: string;
}

export interface Campaign {
  id: number;
  title: string;
  slug: string;
  description: string;
  targetAmount: number;
  currentAmount: number;
  progressPercentage: number;
  startDate?: string;
  endDate?: string;
  imageUrl?: string;
  status: 'UPCOMING' | 'ACTIVE' | 'COMPLETED' | 'CANCELLED';
  featured: boolean;
}

export interface ImpactMetric {
  id: number;
  title: string;
  description?: string;
  value: number;
  unit: string;
  icon?: string;
  displayOrder: number;
  active: boolean;
}

export interface ImpactProject {
  id: number;
  title: string;
  description: string;
  location: string;
  beneficiariesCount?: number;
  imageUrl?: string;
  status: 'PLANNING' | 'ACTIVE' | 'COMPLETED';
  startDate?: string;
  endDate?: string;
}

export interface ImpactStory {
  id: number;
  title: string;
  slug: string;
  excerpt: string;
  content: string;
  imageUrl?: string;
  author?: string;
  published: boolean;
  publishedAt: string;
}

export interface Announcement {
  id: number;
  title: string;
  content: string;
  linkUrl?: string;
  active: boolean;
  startsAt?: string | null;
  endsAt?: string | null;
  createdAt?: string;
}

export interface ContactMessage {
  id: number;
  name: string;
  email: string;
  phone?: string;
  subject: string;
  message: string;
  status: 'NEW' | 'IN_PROGRESS' | 'RESOLVED';
  category?: string;
  archived?: boolean;
  createdAt: string;
}

export interface AuditLog {
  id: number;
  actorUserId?: number;
  actorEmail: string;
  actorRole?: string;
  action: string;
  entityType?: string;
  entityId?: string;
  details?: string;
  result: 'SUCCESS' | 'FAILURE' | 'DENIED';
  ipAddress?: string;
  createdAt: string;
}

export interface AdminUserDetail {
  user: AdminUser;
  lastLoginAt?: string;
  orderCount: number;
  totalSpent: number;
  addressCount: number;
  orders: Order[];
}

export interface AdminAnalytics {
  totalRevenue: number;
  monthlyRevenue: number;
  totalOrders: number;
  paidOrders: number;
  pendingPaymentOrders: number;
  refundsDueCount: number;
  ordersByStatus: Record<string, number>;
  totalCustomers: number;
  totalAdministrators: number;
  totalProducts: number;
  activeProducts: number;
  outOfStockProducts: number;
  lowStockProductsCount: number;
  lowStockThreshold: number;
  totalCampaigns: number;
  activeCampaignsCount: number;
  totalImpactProjects: number;
  activeImpactProjects: number;
  publishedStoriesCount: number;
  newContactMessages: number;
  totalContactMessages: number;
  lowStockProducts: Product[];
  recentOrders: Order[];
  revenueTrend: { label: string; revenue: number; orders: number }[];
  topProducts: { productId: number; productName: string; sku: string; unitsSold: number; revenue: number }[];
  campaignPerformance: Campaign[];
  impactMetrics: ImpactMetric[];
  recentAuditLogs: AuditLog[];
}

export interface AdminNotification {
  id: string;
  severity: 'CRITICAL' | 'WARNING' | 'INFO';
  title: string;
  message: string;
  route: string;
}

export interface ReportTable {
  title: string;
  headers: string[];
  rows: string[][];
  summary: Record<string, unknown>;
}

export interface ProjectDocument {
  id: number;
  title: string;
  category: string;
  summary?: string;
  referenceInfo?: string;
  externalUrl?: string;
  storedFileName?: string;
  originalFileName?: string;
  confidential: boolean;
  uploadedByEmail?: string;
  updatedAt?: string;
}

export interface WebsiteReview {
  id: number;
  reviewArea: string;
  title: string;
  status: 'PENDING' | 'IN_REVIEW' | 'APPROVED' | 'NEEDS_CHANGES';
  findings?: string;
  actionItems?: string;
  reviewerEmail?: string;
  reviewedDate?: string;
  nextReviewDate?: string;
  updatedAt?: string;
}

export interface MaintenanceTask {
  id: number;
  title: string;
  category: string;
  priority: 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
  status: 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED';
  description: string;
  resolutionNotes?: string;
  affectedArea?: string;
  assignedTo?: string;
  reportedByEmail?: string;
  scheduledDate?: string;
  completedDate?: string;
  annualRecurring: boolean;
  updatedAt?: string;
}

export interface TrainingResource {
  id: number;
  title: string;
  resourceType: 'PDF_MANUAL' | 'VIDEO_TUTORIAL' | 'SOP_GUIDE' | 'TRAINING_RECORD';
  topic: string;
  description?: string;
  instructions?: string;
  externalUrl?: string;
  storedFileName?: string;
  originalFileName?: string;
  targetAudience?: string;
  traineeName?: string;
  completed?: boolean;
  completedDate?: string;
  uploadedByEmail?: string;
  updatedAt?: string;
}

export interface AnnualPerformanceReport {
  id: number;
  reportYear: number;
  totalRevenue: number;
  totalOrders: number;
  paidOrders: number;
  newCustomers: number;
  activeProducts: number;
  campaignsCount: number;
  maintenanceCompleted: number;
  maintenanceOpen: number;
  seoReadinessPercent: number;
  trafficAnalyticsStatus?: string;
  roiSummary?: string;
  featureUpgrades?: string;
  technologyUpgrades?: string;
  platformImprovements?: string;
  performanceImprovements?: string;
  futureRequirements?: string;
  generatedByEmail?: string;
  updatedAt?: string;
}

export interface SeoAuditProduct {
  id: number;
  name: string;
  sku: string;
  status: string;
  listingStatus?: string;
  seoTitle?: string;
  seoDescription?: string;
  seoKeywords?: string;
  tags?: string;
  flags: string[];
}

export interface SeoAuditResponse {
  totalProducts: number;
  seoReadyProducts: number;
  seoReadinessPercent: number;
  missingImagesCount: number;
  missingDescriptionsCount: number;
  missingSeoMetaCount: number;
  uploadedListingCount: number;
  publishedStoriesCount: number;
  activeCampaignsCount: number;
  activeProjectsCount: number;
  integrations: {
    ga4Configured: boolean;
    ga4Property?: string | null;
    searchConsoleConfigured: boolean;
    searchConsoleProperty?: string | null;
    googleMerchantConfigured: boolean;
    googleMerchantId?: string | null;
    requiredEnvVars: string[];
  };
  products: SeoAuditProduct[];
}

export type BulkEntityType = 'PRODUCTS' | 'CATEGORIES' | 'INVENTORY' | 'CAMPAIGNS' | 'IMPACT_METRICS';
export type BulkImportMode = 'UPSERT' | 'INSERT_ONLY' | 'UPDATE_ONLY';

export interface BulkFieldDef {
  field: string;
  label: string;
  required: boolean;
}

export interface BulkPreviewRow {
  rowNumber: number;
  identifier: string;
  action: 'CREATE' | 'UPDATE' | 'SKIP' | 'UNMATCHED' | 'AMBIGUOUS' | 'ERROR';
  message: string;
  name?: string;
  category?: string;
  price?: string;
  amazonSkus?: string[];
  imageStatus?: string;
  values: Record<string, string>;
}

export interface BulkRowMessage {
  row: number;
  sku?: string;
  message: string;
}

export interface BulkConflictRecord {
  row: number;
  sku?: string;
  title?: string;
  reason: string;
}

export interface BulkImportResult {
  dryRun: boolean;
  entityType: BulkEntityType;
  mode: BulkImportMode;
  headerRowNumber: number;
  headers: string[];
  suggestedMapping: Record<string, string>;
  availableFields: BulkFieldDef[];
  skuSpanColumns?: string | null;
  amazonSkuCount?: number;
  totalRows: number;
  createdCount: number;
  updatedCount: number;
  skippedCount: number;
  failedCount: number;
  duplicateIdentifiers: string[];
  ambiguousRecords?: BulkConflictRecord[];
  unmatchedRecords?: BulkConflictRecord[];
  createdCategories: string[];
  previewRows: BulkPreviewRow[];
  errors: BulkRowMessage[];
  warnings: BulkRowMessage[];
}

export interface ImportJob {
  id: number;
  entityType: BulkEntityType;
  mode: BulkImportMode;
  fileName: string;
  totalRows: number;
  createdCount: number;
  updatedCount: number;
  skippedCount: number;
  failedCount: number;
  status: 'COMPLETED' | 'PARTIAL' | 'FAILED';
  detailsJson?: string;
  importedByEmail: string;
  createdAt: string;
}
