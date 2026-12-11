import React, { useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import { Download, Edit3, Plus, Search, Trash2, Upload, UploadCloud, X } from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import { BulkImportResult, Category, Page, Product, ProductStatus } from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { toast } from '../store/useToastStore';
import { formatINR, humanize } from '../lib/format';
import { useAdminAuthStore } from '../store/useAdminAuthStore';

interface ProductForm {
  name: string;
  description: string;
  shortDescription: string;
  price: string;
  discountPrice: string;
  sku: string;
  stockQuantity: string;
  categoryId: string;
  impactDescription: string;
  status: ProductStatus;
  featured: boolean;
  imageUrls: string[];
  brand: string;
  manufacturer: string;
  hsnCode: string;
  gstRate: string;
  material: string;
  dimensions: string;
  colour: string;
}

const emptyForm = (categoryId = ''): ProductForm => ({
  name: '', description: '', shortDescription: '', price: '', discountPrice: '', sku: '', stockQuantity: '0',
  categoryId, impactDescription: '', status: 'ACTIVE', featured: false, imageUrls: [],
  brand: '', manufacturer: '', hsnCode: '', gstRate: '', material: '', dimensions: '', colour: '',
});

const toForm = (p: Product): ProductForm => ({
  name: p.name,
  description: p.description || '',
  shortDescription: p.shortDescription || '',
  price: String(p.price),
  discountPrice: p.discountPrice != null ? String(p.discountPrice) : '',
  sku: p.sku,
  stockQuantity: String(p.stockQuantity),
  categoryId: String(p.categoryId),
  impactDescription: p.impactDescription || '',
  status: p.status,
  featured: p.featured,
  imageUrls: p.imageUrls ? [...p.imageUrls] : [],
  brand: p.brand || '',
  manufacturer: p.manufacturer || '',
  hsnCode: p.hsnCode || '',
  gstRate: p.gstRate != null ? String(p.gstRate) : '',
  material: p.material || '',
  dimensions: p.dimensions || '',
  colour: p.colour || '',
});

export const ProductsPage: React.FC = () => {
  const { hasPermission } = useAdminAuthStore();
  const canWrite = hasPermission('PRODUCTS_WRITE');

  const [params, setParams] = useSearchParams();
  const query = params.get('query') || '';
  const status = params.get('status') || '';
  const categoryId = params.get('categoryId') || '';
  const page = Number(params.get('page') || 0);
  const [searchDraft, setSearchDraft] = useState(query);

  const [modalOpen, setModalOpen] = useState(false);
  const [importOpen, setImportOpen] = useState(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [form, setForm] = useState<ProductForm>(emptyForm());
  const [saving, setSaving] = useState(false);
  const [manualUrl, setManualUrl] = useState('');
  const [uploading, setUploading] = useState(false);
  const fileRef = useRef<HTMLInputElement | null>(null);

  const queryClient = useQueryClient();
  const [csvFile, setCsvFile] = useState<File | null>(null);
  const [importResult, setImportResult] = useState<BulkImportResult | null>(null);
  const [importing, setImporting] = useState(false);
  const [autoSerialSku, setAutoSerialSku] = useState(true);
  const [fallbackCategory, setFallbackCategory] = useState('Warli Painting');
  const [fallbackStock, setFallbackStock] = useState('10');

  const { data: productsPage, isLoading, refetch } = useQuery<Page<Product>>({
    queryKey: ['admin-products', query, status, categoryId, page],
    queryFn: async () =>
      (await adminApi.get('/admin/products', {
        params: {
          query: query || undefined,
          status: status || undefined,
          categoryId: categoryId || undefined,
          page,
          size: 20,
        },
      })).data.data,
    placeholderData: keepPreviousData,
  });

  const { data: categories } = useQuery<Category[]>({
    queryKey: ['admin-categories'],
    queryFn: async () => (await adminApi.get('/admin/categories')).data.data,
  });

  const setParam = (key: string, value: string) => {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value);
    else next.delete(key);
    if (key !== 'page') next.delete('page');
    setParams(next);
  };

  const openCreate = () => {
    setEditingId(null);
    setForm(emptyForm(categories?.[0]?.id?.toString() || ''));
    setModalOpen(true);
  };

  const openEdit = (p: Product) => {
    setEditingId(p.id);
    setForm(toForm(p));
    setModalOpen(true);
  };

  const handleUploadImages = async (files: FileList | null) => {
    if (!files || files.length === 0) return;
    setUploading(true);
    try {
      const fd = new FormData();
      Array.from(files).forEach((f) => fd.append('files', f));
      const res = await adminApi.post('/admin/products/upload-images', fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      setForm((prev) => ({ ...prev, imageUrls: [...prev.imageUrls, ...res.data.data] }));
      toast.success('Images uploaded');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setUploading(false);
      if (fileRef.current) fileRef.current.value = '';
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const price = parseFloat(form.price);
    const discountPrice = form.discountPrice ? parseFloat(form.discountPrice) : null;
    if (discountPrice != null && discountPrice > price) {
      toast.error('Discount price cannot exceed regular price');
      return;
    }
    setSaving(true);
    try {
      const payload = {
        name: form.name.trim(),
        description: form.description,
        shortDescription: form.shortDescription,
        price,
        discountPrice,
        sku: form.sku.trim(),
        stockQuantity: parseInt(form.stockQuantity, 10),
        categoryId: parseInt(form.categoryId, 10),
        impactDescription: form.impactDescription,
        status: form.status,
        featured: form.featured,
        imageUrls: form.imageUrls.filter(Boolean),
        brand: form.brand,
        manufacturer: form.manufacturer,
        hsnCode: form.hsnCode,
        gstRate: form.gstRate ? parseFloat(form.gstRate) : null,
        material: form.material,
        dimensions: form.dimensions,
        colour: form.colour,
      };
      if (editingId) await adminApi.put(`/admin/products/${editingId}`, payload);
      else await adminApi.post('/admin/products', payload);
      toast.success(editingId ? 'Product updated' : 'Product created');
      setModalOpen(false);
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const togglePublish = async (p: Product) => {
    const nextStatus: ProductStatus = p.status === 'INACTIVE' ? (p.stockQuantity > 0 ? 'ACTIVE' : 'OUT_OF_STOCK') : 'INACTIVE';
    try {
      await adminApi.put(`/admin/products/${p.id}`, {
        name: p.name, description: p.description, shortDescription: p.shortDescription,
        price: p.price, discountPrice: p.discountPrice, sku: p.sku, stockQuantity: p.stockQuantity,
        categoryId: p.categoryId, impactDescription: p.impactDescription, status: nextStatus,
        featured: p.featured, imageUrls: p.imageUrls, brand: p.brand, manufacturer: p.manufacturer,
        hsnCode: p.hsnCode, gstRate: p.gstRate, material: p.material, dimensions: p.dimensions, colour: p.colour,
      });
      toast.success(nextStatus === 'INACTIVE' ? 'Product unpublished' : 'Product published');
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const handleDelete = async (p: Product) => {
    if (!confirm(`Delete or archive "${p.name}"? Products with order history are archived.`)) return;
    try {
      const res = await adminApi.delete(`/admin/products/${p.id}`);
      toast.success(res.data.message);
      refetch();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const runCsvImport = async (dryRun: boolean) => {
    if (!csvFile) return;
    setImporting(true);
    try {
      const fd = new FormData();
      fd.append('file', csvFile);
      fd.append('entityType', 'PRODUCTS');
      fd.append('mode', 'UPSERT');
      fd.append('autoGenerateSkuFromSerial', String(autoSerialSku));
      if (fallbackCategory.trim()) fd.append('defaultCategory', fallbackCategory.trim());
      if (fallbackStock.trim() !== '') fd.append('defaultStock', fallbackStock.trim());

      const endpoint = dryRun ? '/admin/bulk/preview' : '/admin/bulk/execute';
      const res = await adminApi.post(endpoint, fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      setImportResult(res.data.data);
      if (!dryRun) {
        toast.success('Catalogue imported permanently to database');
        refetch();
        queryClient.invalidateQueries({ queryKey: ['admin-categories'] });
        queryClient.invalidateQueries({ queryKey: ['admin-bulk-history'] });
        queryClient.invalidateQueries({ queryKey: ['admin-analytics'] });
      } else {
        toast.success('Import preview ready (no database changes made)');
      }
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setImporting(false);
    }
  };

  const exportCsv = async () => {
    try {
      const res = await adminApi.get('/admin/products/export', { responseType: 'blob' });
      const url = URL.createObjectURL(res.data as Blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'catalogue-export.csv';
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white">Product Management</h1>
          <p className="text-xs text-slate-400 mt-1">Manage catalog items, pricing, images, and storefront visibility.</p>
        </div>
        {canWrite && (
          <div className="flex flex-wrap gap-2">
            <button onClick={() => setImportOpen((v) => !v)} className="admin-btn-secondary flex items-center gap-1.5">
              <Upload className="w-3.5 h-3.5" /> Import CSV
            </button>
            <button onClick={exportCsv} className="admin-btn-secondary flex items-center gap-1.5">
              <Download className="w-3.5 h-3.5" /> Export CSV
            </button>
            <button onClick={openCreate} className="admin-btn-primary flex items-center gap-1.5">
              <Plus className="w-3.5 h-3.5" /> New Product
            </button>
          </div>
        )}
      </div>

      {importOpen && canWrite && (
        <div className="admin-card p-5 space-y-4 text-xs">
          <div className="flex justify-between items-center">
            <div>
              <h2 className="font-bold text-white">Spreadsheet Catalogue Import (.csv / .xlsx)</h2>
              <p className="text-[11px] text-slate-400">
                Supports Amazon Warli master sheets (AWP_XX right-hand SKUs) as well as standard CSV catalogues.
              </p>
            </div>
            <button onClick={() => setImportOpen(false)} className="text-slate-400 hover:text-white"><X className="w-4 h-4" /></button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
            <div>
              <label className="admin-label">Spreadsheet File (.csv / .xlsx)</label>
              <input
                type="file"
                accept=".csv,.xlsx,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                onChange={(e) => { setCsvFile(e.target.files?.[0] || null); setImportResult(null); }}
                className="admin-input text-xs"
              />
            </div>
            <div>
              <label className="admin-label">Fallback Category (if sheet lacks Category)</label>
              <input
                type="text"
                value={fallbackCategory}
                onChange={(e) => setFallbackCategory(e.target.value)}
                placeholder="Warli Painting"
                className="admin-input"
              />
            </div>
            <div>
              <label className="admin-label">Default Stock (if column missing)</label>
              <input
                type="number"
                min={0}
                value={fallbackStock}
                onChange={(e) => setFallbackStock(e.target.value)}
                placeholder="10"
                className="admin-input"
              />
            </div>
          </div>
          <label className="flex items-center gap-2 text-slate-300 cursor-pointer">
            <input
              type="checkbox"
              checked={autoSerialSku}
              onChange={(e) => setAutoSerialSku(e.target.checked)}
              className="accent-amber-500"
            />
            <span>
              Assign fallback serial SKU (<code className="text-amber-300">WH-SL-XXX</code>) when a row has no Amazon <code className="text-amber-300">AWP_XX</code> SKU
            </span>
          </label>
          <div className="flex gap-2">
            <button disabled={!csvFile || importing} onClick={() => runCsvImport(true)} className="admin-btn-secondary">
              {importing ? 'Processing…' : 'Preview & Validate (Dry Run)'}
            </button>
            <button disabled={!csvFile || importing} onClick={() => confirm('Commit spreadsheet import to database?') && runCsvImport(false)} className="admin-btn-primary">
              Import Now
            </button>
          </div>
          {importResult && (
            <div className="p-3 rounded-xl bg-slate-950 border border-slate-800 space-y-2">
              <p className="font-semibold text-white">
                {importResult.dryRun ? 'Dry-run Preview' : 'Committed to DB'}: {importResult.totalRows} rows ·{' '}
                <span className="text-emerald-400">{importResult.createdCount} created</span> ·{' '}
                <span className="text-sky-400">{importResult.updatedCount} updated</span> ·{' '}
                <span className="text-amber-400">{importResult.skippedCount} skipped</span> ·{' '}
                <span className="text-rose-400">{importResult.failedCount} failed</span>
              </p>
              {importResult.skuSpanColumns && (
                <p className="text-sky-300 text-[11px]">
                  Amazon SKU section: {importResult.skuSpanColumns} ({importResult.amazonSkuCount ?? 0} AWP_XX codes detected)
                </p>
              )}
              {(importResult.ambiguousRecords?.length ?? 0) > 0 && (
                <p className="text-fuchsia-300 text-[11px]">
                  Ambiguous / Shared SKU conflicts ({importResult.ambiguousRecords!.length}):{' '}
                  {importResult.ambiguousRecords!.slice(0, 3).map((c) => `Row ${c.row} [${c.sku}]: ${c.reason}`).join(' | ')}
                </p>
              )}
              {(importResult.unmatchedRecords?.length ?? 0) > 0 && (
                <p className="text-orange-300 text-[11px]">
                  Unmatched / Missing Amazon SKU rows: {importResult.unmatchedRecords!.length}
                </p>
              )}
              {importResult.previewRows.length > 0 && (
                <div className="overflow-x-auto max-h-56 border border-slate-800 rounded-lg">
                  <table className="w-full text-left text-[11px]">
                    <thead className="bg-slate-900 text-slate-400 sticky top-0">
                      <tr>
                        <th className="px-2 py-1.5">Row</th>
                        <th className="px-2 py-1.5">Name</th>
                        <th className="px-2 py-1.5">SKU / Amazon Refs</th>
                        <th className="px-2 py-1.5">Category</th>
                        <th className="px-2 py-1.5">Price</th>
                        <th className="px-2 py-1.5">Image</th>
                        <th className="px-2 py-1.5">Action</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-800/70">
                      {importResult.previewRows.slice(0, 50).map((r) => (
                        <tr key={r.rowNumber}>
                          <td className="px-2 py-1 text-slate-500 font-mono">{r.rowNumber}</td>
                          <td className="px-2 py-1 text-white max-w-[160px] truncate">{r.name || '—'}</td>
                          <td className="px-2 py-1 font-mono text-amber-300">
                            {r.identifier || '—'}
                            {r.amazonSkus && r.amazonSkus.length > 1 ? ` (+${r.amazonSkus.length - 1})` : ''}
                          </td>
                          <td className="px-2 py-1 text-slate-300">{r.category || '—'}</td>
                          <td className="px-2 py-1 text-emerald-300 font-mono">{r.price ? `₹${r.price}` : '—'}</td>
                          <td className="px-2 py-1 text-slate-400 max-w-[120px] truncate">{r.imageStatus || '—'}</td>
                          <td className="px-2 py-1 font-semibold">{r.action}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
              {importResult.errors.slice(0, 15).map((e, i) => (
                <p key={i} className="text-rose-300">Row {e.row}{e.sku ? ` (${e.sku})` : ''}: {e.message}</p>
              ))}
            </div>
          )}
        </div>
      )}

      <div className="flex flex-col sm:flex-row gap-3 text-xs">
        <form onSubmit={(e) => { e.preventDefault(); setParam('query', searchDraft.trim()); }} className="relative flex-1">
          <input value={searchDraft} onChange={(e) => setSearchDraft(e.target.value)} placeholder="Search by name, SKU, material…" className="admin-input pl-8" />
          <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-3" />
        </form>
        <select value={categoryId} onChange={(e) => setParam('categoryId', e.target.value)} className="admin-input sm:w-44">
          <option value="">All categories</option>
          {categories?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
        <select value={status} onChange={(e) => setParam('status', e.target.value)} className="admin-input sm:w-40">
          <option value="">All statuses</option>
          <option value="ACTIVE">Active</option>
          <option value="OUT_OF_STOCK">Out of stock</option>
          <option value="INACTIVE">Unpublished</option>
        </select>
      </div>

      {isLoading ? <LoadingSpinner /> : (
        <div className="admin-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs text-slate-300">
              <thead className="bg-slate-950/70 text-[10px] uppercase text-slate-500">
                <tr>
                  <th className="p-3">Product</th>
                  <th className="p-3">SKU</th>
                  <th className="p-3">Category</th>
                  <th className="p-3">Price</th>
                  <th className="p-3">Stock</th>
                  <th className="p-3">Status</th>
                  {canWrite && <th className="p-3 text-right">Actions</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/80">
                {(productsPage?.content || []).map((p) => (
                  <tr key={p.id} className="hover:bg-slate-800/40">
                    <td className="p-3">
                      <p className="font-semibold text-white">{p.name}</p>
                      {p.featured && <span className="text-[10px] text-amber-400">Featured</span>}
                    </td>
                    <td className="p-3 font-mono text-[11px]">{p.sku}</td>
                    <td className="p-3">{p.categoryName}</td>
                    <td className="p-3">
                      <span className="font-bold text-emerald-400">{formatINR(p.discountPrice ?? p.price)}</span>
                      {p.discountPrice != null && <span className="ml-1.5 line-through text-slate-500">{formatINR(p.price)}</span>}
                    </td>
                    <td className="p-3 font-bold">{p.stockQuantity}</td>
                    <td className="p-3">
                      <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                        p.status === 'ACTIVE' ? 'bg-emerald-950 text-emerald-300 border border-emerald-800' :
                        p.status === 'OUT_OF_STOCK' ? 'bg-amber-950 text-amber-300 border border-amber-800' :
                        'bg-slate-800 text-slate-400'
                      }`}>{humanize(p.status)}</span>
                    </td>
                    {canWrite && (
                      <td className="p-3 text-right space-x-1 whitespace-nowrap">
                        <button onClick={() => togglePublish(p)} className="px-2 py-1 rounded-lg border border-slate-700 text-[10px] hover:border-amber-500">
                          {p.status === 'INACTIVE' ? 'Publish' : 'Unpublish'}
                        </button>
                        <button onClick={() => openEdit(p)} className="p-1.5 text-slate-300 hover:text-amber-400" aria-label={`Edit ${p.name}`}><Edit3 className="w-4 h-4 inline" /></button>
                        <button onClick={() => handleDelete(p)} className="p-1.5 text-slate-400 hover:text-rose-400" aria-label={`Delete ${p.name}`}><Trash2 className="w-4 h-4 inline" /></button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
      <Pagination page={page} totalPages={productsPage?.totalPages ?? 0} onPageChange={(n) => setParam('page', String(n))} />

      {modalOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <form onSubmit={handleSubmit} className="bg-slate-900 border border-slate-700 rounded-2xl max-w-2xl w-full max-h-[90vh] overflow-y-auto p-6 space-y-4 text-xs">
            <div className="flex justify-between items-center">
              <h2 className="text-base font-bold text-white">{editingId ? 'Edit Product' : 'Create Product'}</h2>
              <button type="button" onClick={() => setModalOpen(false)} className="text-slate-400 hover:text-white"><X className="w-5 h-5" /></button>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div><label className="admin-label">Product Name</label><input required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className="admin-input" /></div>
              <div><label className="admin-label">SKU</label><input required value={form.sku} onChange={(e) => setForm({ ...form, sku: e.target.value })} className="admin-input" /></div>
              <div><label className="admin-label">Price (INR)</label><input required type="number" step="0.01" min="0.01" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} className="admin-input" /></div>
              <div><label className="admin-label">Discount Price</label><input type="number" step="0.01" min="0" value={form.discountPrice} onChange={(e) => setForm({ ...form, discountPrice: e.target.value })} className="admin-input" /></div>
              <div><label className="admin-label">Stock Quantity</label><input required type="number" min="0" value={form.stockQuantity} onChange={(e) => setForm({ ...form, stockQuantity: e.target.value })} className="admin-input" /></div>
              <div>
                <label className="admin-label">Category</label>
                <select required value={form.categoryId} onChange={(e) => setForm({ ...form, categoryId: e.target.value })} className="admin-input">
                  <option value="">Select category…</option>
                  {categories?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
              </div>
              <div>
                <label className="admin-label">Status</label>
                <select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value as ProductStatus })} className="admin-input">
                  <option value="ACTIVE">Active</option>
                  <option value="OUT_OF_STOCK">Out of stock</option>
                  <option value="INACTIVE">Unpublished</option>
                </select>
              </div>
              <label className="flex items-center gap-2 pt-6 text-slate-200">
                <input type="checkbox" checked={form.featured} onChange={(e) => setForm({ ...form, featured: e.target.checked })} className="accent-amber-500" />
                Featured on storefront
              </label>
            </div>
            <div><label className="admin-label">Short Description</label><input value={form.shortDescription} onChange={(e) => setForm({ ...form, shortDescription: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Full Description</label><textarea rows={3} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} className="admin-input" /></div>
            <div><label className="admin-label">Impact Note</label><input value={form.impactDescription} onChange={(e) => setForm({ ...form, impactDescription: e.target.value })} className="admin-input" /></div>

            <div className="space-y-2 border-t border-slate-800 pt-3">
              <label className="admin-label">Images</label>
              <div className="flex gap-2">
                <input type="file" ref={fileRef} multiple accept="image/*" onChange={(e) => handleUploadImages(e.target.files)} className="hidden" />
                <button type="button" onClick={() => fileRef.current?.click()} disabled={uploading} className="admin-btn-secondary flex items-center gap-1.5">
                  <UploadCloud className="w-3.5 h-3.5" /> {uploading ? 'Uploading…' : 'Upload Photos'}
                </button>
                <input value={manualUrl} onChange={(e) => setManualUrl(e.target.value)} placeholder="Or paste image URL…" className="admin-input flex-1" />
                <button type="button" onClick={() => { if (manualUrl.trim()) { setForm({ ...form, imageUrls: [...form.imageUrls, manualUrl.trim()] }); setManualUrl(''); } }} className="admin-btn-secondary">Add URL</button>
              </div>
              <div className="flex flex-wrap gap-2">
                {form.imageUrls.map((url, idx) => (
                  <div key={`${url}-${idx}`} className="flex items-center gap-1.5 bg-slate-950 border border-slate-800 px-2 py-1 rounded-lg">
                    <span className="truncate max-w-[160px] text-[10px]">{url}</span>
                    <button type="button" onClick={() => setForm({ ...form, imageUrls: form.imageUrls.filter((_, i) => i !== idx) })} className="text-rose-400"><X className="w-3 h-3" /></button>
                  </div>
                ))}
              </div>
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setModalOpen(false)} className="admin-btn-secondary">Cancel</button>
              <button type="submit" disabled={saving} className="admin-btn-primary">{saving ? 'Saving…' : 'Save Product'}</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
