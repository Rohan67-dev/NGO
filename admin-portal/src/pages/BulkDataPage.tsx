import React, { useMemo, useRef, useState } from 'react';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  CheckCircle2,
  Database,
  Download,
  Eye,
  FileSpreadsheet,
  RefreshCw,
  UploadCloud,
  XCircle,
} from 'lucide-react';
import { adminApi, getErrorMessage } from '../api/adminApi';
import {
  BulkEntityType,
  BulkImportMode,
  BulkImportResult,
  ImportJob,
  Page,
} from '../types';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { Pagination } from '../components/Pagination';
import { toast } from '../store/useToastStore';
import { useAdminAuthStore } from '../store/useAdminAuthStore';
import { formatDateTime } from '../lib/format';

const ALL_ENTITIES: { key: BulkEntityType; label: string; scope: 'CATALOG' | 'IMPACT' }[] = [
  { key: 'PRODUCTS', label: 'Products & Catalog', scope: 'CATALOG' },
  { key: 'CATEGORIES', label: 'Categories', scope: 'CATALOG' },
  { key: 'INVENTORY', label: 'Inventory Stock Levels', scope: 'CATALOG' },
  { key: 'CAMPAIGNS', label: 'NGO Campaigns', scope: 'IMPACT' },
  { key: 'IMPACT_METRICS', label: 'Impact Metrics', scope: 'IMPACT' },
];

const IMPORT_MODES: { value: BulkImportMode; label: string; hint: string }[] = [
  { value: 'UPSERT', label: 'Insert or Update (Upsert)', hint: 'Creates missing records and updates matching ones without blanking existing fields.' },
  { value: 'INSERT_ONLY', label: 'Insert Only', hint: 'Creates only new records; existing matching identifiers are skipped.' },
  { value: 'UPDATE_ONLY', label: 'Update Only', hint: 'Updates existing matching records; unknown identifiers are skipped.' },
];

const ACTION_BADGE: Record<string, string> = {
  CREATE: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30',
  UPDATE: 'bg-sky-500/15 text-sky-300 border-sky-500/30',
  SKIP: 'bg-amber-500/15 text-amber-300 border-amber-500/30',
  UNMATCHED: 'bg-orange-500/15 text-orange-300 border-orange-500/30',
  AMBIGUOUS: 'bg-fuchsia-500/15 text-fuchsia-300 border-fuchsia-500/30',
  ERROR: 'bg-rose-500/15 text-rose-300 border-rose-500/30',
};

export const BulkDataPage: React.FC = () => {
  const queryClient = useQueryClient();
  const role = useAdminAuthStore((s) => s.user?.role);

  const availableEntities = useMemo(() => {
    if (role === 'INVENTORY_MANAGER') return ALL_ENTITIES.filter((e) => e.scope === 'CATALOG');
    if (role === 'STAFF') return ALL_ENTITIES.filter((e) => e.scope === 'IMPACT');
    return ALL_ENTITIES;
  }, [role]);

  const [entityType, setEntityType] = useState<BulkEntityType>(availableEntities[0]?.key || 'PRODUCTS');
  const [mode, setMode] = useState<BulkImportMode>('UPSERT');
  const [file, setFile] = useState<File | null>(null);
  const [autoGenerateSkuFromSerial, setAutoGenerateSkuFromSerial] = useState(true);
  const [defaultCategory, setDefaultCategory] = useState('Warli Painting');
  const [defaultStock, setDefaultStock] = useState('10');
  const [columnMapping, setColumnMapping] = useState<Record<string, string>>({});
  const [result, setResult] = useState<BulkImportResult | null>(null);
  const [submitting, setSubmitting] = useState<'preview' | 'execute' | null>(null);
  const [downloading, setDownloading] = useState<string | null>(null);
  const [historyFilter, setHistoryFilter] = useState<string>('');
  const [historyPage, setHistoryPage] = useState(0);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const { data: historyData, isLoading: historyLoading } = useQuery<Page<ImportJob>>({
    queryKey: ['admin-bulk-history', historyFilter, historyPage],
    queryFn: async () =>
      (
        await adminApi.get('/admin/bulk/history', {
          params: {
            entityType: historyFilter || undefined,
            page: historyPage,
            size: 10,
          },
        })
      ).data.data,
    placeholderData: keepPreviousData,
  });

  const handleEntityChange = (next: BulkEntityType) => {
    setEntityType(next);
    setResult(null);
    setColumnMapping({});
  };

  const handleFileChange = (nextFile: File | null) => {
    setFile(nextFile);
    setResult(null);
    setColumnMapping({});
  };

  const buildFormData = (customMapping?: Record<string, string>) => {
    if (!file) return null;
    const fd = new FormData();
    fd.append('file', file);
    fd.append('entityType', entityType);
    fd.append('mode', mode);
    const activeMap = customMapping ?? columnMapping;
    if (Object.keys(activeMap).length > 0) {
      fd.append('columnMapping', JSON.stringify(activeMap));
    }
    if (entityType === 'PRODUCTS') {
      fd.append('autoGenerateSkuFromSerial', String(autoGenerateSkuFromSerial));
      if (defaultCategory.trim()) fd.append('defaultCategory', defaultCategory.trim());
      if (defaultStock.trim() !== '') fd.append('defaultStock', defaultStock.trim());
    }
    return fd;
  };

  const runPreview = async (overrideMapping?: Record<string, string>) => {
    const fd = buildFormData(overrideMapping);
    if (!fd) {
      toast.error('Please select a CSV file first');
      return;
    }
    setSubmitting('preview');
    try {
      const res = await adminApi.post('/admin/bulk/preview', fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      const data: BulkImportResult = res.data.data;
      setResult(data);
      if (!overrideMapping) {
        setColumnMapping(data.suggestedMapping || {});
      }
      toast.success(`Preview ready: ${data.totalRows} row(s) analyzed (no DB changes made)`);
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSubmitting(null);
    }
  };

  const commitImport = async () => {
    const fd = buildFormData();
    if (!fd) {
      toast.error('Please select a CSV file first');
      return;
    }
    setSubmitting('execute');
    try {
      const res = await adminApi.post('/admin/bulk/execute', fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      const data: BulkImportResult = res.data.data;
      setResult(data);
      toast.success(
        `Committed to DB: ${data.createdCount} created, ${data.updatedCount} updated, ${data.skippedCount} skipped, ${data.failedCount} failed`
      );
      queryClient.invalidateQueries({ queryKey: ['admin-bulk-history'] });
      queryClient.invalidateQueries({ queryKey: ['admin-products'] });
      queryClient.invalidateQueries({ queryKey: ['admin-categories'] });
      queryClient.invalidateQueries({ queryKey: ['admin-inventory'] });
      queryClient.invalidateQueries({ queryKey: ['admin-campaigns'] });
      queryClient.invalidateQueries({ queryKey: ['admin-impact-metrics'] });
      queryClient.invalidateQueries({ queryKey: ['admin-analytics'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSubmitting(null);
    }
  };

  const downloadBlob = async (urlPath: string, filename: string, key: string) => {
    setDownloading(key);
    try {
      const res = await adminApi.get(urlPath, { responseType: 'blob' });
      const url = URL.createObjectURL(res.data as Blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = filename;
      a.click();
      URL.revokeObjectURL(url);
      toast.success(`Downloaded ${filename}`);
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDownloading(null);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-white flex items-center gap-2">
            <Database className="w-6 h-6 text-amber-400" />
            Bulk Data Import &amp; Export
          </h1>
          <p className="text-xs text-slate-400 mt-1">
            Preview, validate, map spreadsheet columns (.csv &amp; .xlsx), convert Amazon AWP_XX SKUs, and commit transactional imports.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <button
            disabled={!!downloading}
            onClick={() =>
              downloadBlob(
                `/admin/bulk/templates/${entityType}`,
                `${entityType.toLowerCase()}-template.csv`,
                'template'
              )
            }
            className="admin-btn-secondary flex items-center gap-1.5"
          >
            <Download className="w-3.5 h-3.5" /> CSV Template
          </button>
          <button
            disabled={!!downloading}
            onClick={() =>
              downloadBlob(
                `/admin/bulk/export/${entityType}?format=csv`,
                `${entityType.toLowerCase()}-export.csv`,
                'csv'
              )
            }
            className="admin-btn-secondary flex items-center gap-1.5"
          >
            <Download className="w-3.5 h-3.5" /> Export CSV
          </button>
          <button
            disabled={!!downloading}
            onClick={() =>
              downloadBlob(
                `/admin/bulk/export/${entityType}?format=xlsx`,
                `${entityType.toLowerCase()}-export.xlsx`,
                'xlsx'
              )
            }
            className="admin-btn-primary flex items-center gap-1.5"
          >
            <FileSpreadsheet className="w-3.5 h-3.5" /> Export Excel (.xlsx)
          </button>
        </div>
      </div>

      {/* Step 1: Configuration & File Upload */}
      <div className="admin-card p-5 space-y-4">
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
          <div>
            <label className="block text-xs font-medium text-slate-300 mb-1.5">Target Database Entity</label>
            <select
              value={entityType}
              onChange={(e) => handleEntityChange(e.target.value as BulkEntityType)}
              className="admin-input w-full"
            >
              {availableEntities.map((ent) => (
                <option key={ent.key} value={ent.key}>
                  {ent.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-300 mb-1.5">Import Mode</label>
            <select
              value={mode}
              onChange={(e) => setMode(e.target.value as BulkImportMode)}
              className="admin-input w-full"
            >
              {IMPORT_MODES.map((m) => (
                <option key={m.value} value={m.value}>
                  {m.label}
                </option>
              ))}
            </select>
            <p className="text-[11px] text-slate-400 mt-1">
              {IMPORT_MODES.find((m) => m.value === mode)?.hint}
            </p>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-300 mb-1.5">Spreadsheet File (.csv / .xlsx)</label>
            <div className="flex items-center gap-2">
              <input
                ref={fileInputRef}
                type="file"
                accept=".csv,.xlsx,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                onChange={(e) => handleFileChange(e.target.files?.[0] || null)}
                className="admin-input w-full text-xs file:mr-2 file:py-1 file:px-2 file:rounded file:border-0 file:text-xs file:bg-slate-700 file:text-slate-100"
              />
            </div>
            {file && (
              <p className="text-[11px] text-emerald-400 mt-1">
                Selected: {file.name} ({Math.max(1, Math.round(file.size / 1024))} KB)
              </p>
            )}
          </div>
        </div>

        {entityType === 'PRODUCTS' && (
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4 pt-3 border-t border-slate-800">
            <label className="flex items-start gap-2.5 text-xs text-slate-300 cursor-pointer pt-1">
              <input
                type="checkbox"
                checked={autoGenerateSkuFromSerial}
                onChange={(e) => setAutoGenerateSkuFromSerial(e.target.checked)}
                className="mt-0.5 rounded border-slate-600 bg-slate-800 text-amber-500"
              />
              <span>
                <span className="font-medium text-white block">Assign fallback serial SKU (WH-SL-XXX)</span>
                <span className="text-[11px] text-slate-400">
                  Numeric Amazon SKUs (e.g. 14, 13) always convert to AWP_14, AWP_13. Uncheck to flag rows without AWP_XX SKUs as Unmatched.
                </span>
              </span>
            </label>

            <div>
              <label className="block text-xs font-medium text-slate-300 mb-1">Fallback Category Name</label>
              <input
                type="text"
                value={defaultCategory}
                onChange={(e) => setDefaultCategory(e.target.value)}
                placeholder="e.g. Warli Painting"
                className="admin-input w-full"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-300 mb-1">Default Stock (if column missing)</label>
              <input
                type="number"
                min={0}
                value={defaultStock}
                onChange={(e) => setDefaultStock(e.target.value)}
                placeholder="0"
                className="admin-input w-full"
              />
            </div>
          </div>
        )}

        <div className="flex flex-wrap items-center justify-between gap-3 pt-2">
          <div className="text-xs text-slate-400">
            Step 1: Run <strong className="text-slate-200">Preview &amp; Validate</strong> before committing to the database.
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              disabled={!file || !!submitting}
              onClick={() => runPreview()}
              className="admin-btn-secondary flex items-center gap-1.5"
            >
              <Eye className="w-4 h-4" />
              {submitting === 'preview' ? 'Analyzing CSV...' : 'Preview & Validate'}
            </button>
            <button
              type="button"
              disabled={!file || !result || !!submitting}
              onClick={commitImport}
              className="admin-btn-primary flex items-center gap-1.5"
            >
              <UploadCloud className="w-4 h-4" />
              {submitting === 'execute' ? 'Committing Transaction...' : 'Commit Import to Database'}
            </button>
          </div>
        </div>
      </div>

      {/* Step 2: Validation & Preview Result */}
      {result && (
        <div className="space-y-4">
          <div
            className={`admin-card p-4 border ${
              result.dryRun
                ? 'border-sky-500/40 bg-sky-950/20'
                : result.failedCount === 0
                ? 'border-emerald-500/40 bg-emerald-950/20'
                : 'border-amber-500/40 bg-amber-950/20'
            }`}
          >
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="flex items-center gap-2.5">
                {result.dryRun ? (
                  <Eye className="w-5 h-5 text-sky-400 shrink-0" />
                ) : (
                  <CheckCircle2 className="w-5 h-5 text-emerald-400 shrink-0" />
                )}
                <div>
                  <h2 className="text-sm font-semibold text-white">
                    {result.dryRun
                      ? `Dry-Run Preview (Header detected at row ${result.headerRowNumber} — Zero DB writes)`
                      : 'Database Transaction Committed'}
                  </h2>
                  <p className="text-xs text-slate-300">
                    Entity: {result.entityType} | Mode: {result.mode} | Total Data Rows: {result.totalRows}
                  </p>
                </div>
              </div>

              <div className="flex flex-wrap gap-2 text-xs font-medium">
                <span className="px-2.5 py-1 rounded bg-emerald-500/15 text-emerald-300">
                  Created: {result.createdCount}
                </span>
                <span className="px-2.5 py-1 rounded bg-sky-500/15 text-sky-300">
                  Updated: {result.updatedCount}
                </span>
                <span className="px-2.5 py-1 rounded bg-amber-500/15 text-amber-300">
                  Skipped: {result.skippedCount}
                </span>
                <span className="px-2.5 py-1 rounded bg-rose-500/15 text-rose-300">
                  Failed: {result.failedCount}
                </span>
              </div>
            </div>

            {result.skuSpanColumns && (
              <p className="text-xs text-sky-300 mt-2">
                Detected Amazon SKU section: {result.skuSpanColumns}
                {typeof result.amazonSkuCount === 'number' ? ` (${result.amazonSkuCount} AWP_XX SKU reference(s) detected across sheet)` : ''}
              </p>
            )}

            {result.createdCategories.length > 0 && (
              <p className="text-xs text-emerald-300 mt-2">
                Categories resolved/created: {result.createdCategories.join(', ')}
              </p>
            )}

            {result.duplicateIdentifiers.length > 0 && (
              <div className="mt-2 flex items-start gap-2 text-xs text-rose-300">
                <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
                <span>
                  Duplicate identifiers detected in CSV: {result.duplicateIdentifiers.slice(0, 15).join(', ')}
                  {result.duplicateIdentifiers.length > 15 ? ` (+${result.duplicateIdentifiers.length - 15} more)` : ''}
                </span>
              </div>
            )}
          </div>

          {/* Interactive Column Mapping */}
          <div className="admin-card p-5 space-y-3">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div>
                <h3 className="text-sm font-semibold text-white">CSV Column Mapping</h3>
                <p className="text-xs text-slate-400">
                  Adjust any column-to-database field mapping and re-run preview before committing.
                </p>
              </div>
              <button
                type="button"
                disabled={!!submitting}
                onClick={() => runPreview(columnMapping)}
                className="admin-btn-secondary flex items-center gap-1.5 text-xs"
              >
                <RefreshCw className="w-3.5 h-3.5" /> Re-run Preview with Mapping
              </button>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3 max-h-64 overflow-y-auto pr-1">
              {result.headers.map((header) => (
                <div key={header} className="bg-slate-900/70 border border-slate-800 rounded p-2.5">
                  <div className="text-[11px] font-medium text-slate-300 truncate mb-1" title={header}>
                    CSV: {header}
                  </div>
                  <select
                    value={columnMapping[header] ?? '__IGNORE__'}
                    onChange={(e) =>
                      setColumnMapping((prev) => ({
                        ...prev,
                        [header]: e.target.value,
                      }))
                    }
                    className="admin-input w-full text-xs py-1"
                  >
                    <option value="__IGNORE__">-- Extra Attribute / Ignore --</option>
                    {result.availableFields.map((f) => (
                      <option key={f.field} value={f.field}>
                        {f.label} {f.required ? '*' : ''}
                      </option>
                    ))}
                  </select>
                </div>
              ))}
            </div>
          </div>

          {/* Preview Rows Table */}
          {result.previewRows.length > 0 && (
            <div className="admin-card overflow-hidden">
              <div className="px-4 py-3 border-b border-slate-800 flex items-center justify-between">
                <h3 className="text-sm font-semibold text-white">
                  Record Preview (showing {result.previewRows.length} of {result.totalRows} rows)
                </h3>
              </div>
              <div className="overflow-x-auto max-h-[28rem]">
                <table className="w-full text-left text-xs">
                  <thead className="bg-slate-900/95 text-slate-400 uppercase text-[11px] sticky top-0">
                    <tr>
                      <th className="px-3 py-2.5">Row #</th>
                      <th className="px-3 py-2.5">Product Name</th>
                      <th className="px-3 py-2.5">Primary SKU &amp; Amazon Refs</th>
                      <th className="px-3 py-2.5">Category</th>
                      <th className="px-3 py-2.5">Price</th>
                      <th className="px-3 py-2.5">Image</th>
                      <th className="px-3 py-2.5">Action</th>
                      <th className="px-3 py-2.5">Status / Validation</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/80">
                    {result.previewRows.map((row) => (
                      <tr key={row.rowNumber} className="hover:bg-slate-800/40 align-top">
                        <td className="px-3 py-2 text-slate-400 font-mono">{row.rowNumber}</td>
                        <td className="px-3 py-2 text-white font-medium max-w-xs">
                          {row.name || row.values?.name || row.values?.title || '—'}
                        </td>
                        <td className="px-3 py-2 font-mono text-slate-200 max-w-xs">
                          <div>{row.identifier || '—'}</div>
                          {row.amazonSkus && row.amazonSkus.length > 1 && (
                            <div className="text-[10px] text-amber-300 mt-0.5 break-words">
                              All Amazon SKUs ({row.amazonSkus.length}): {row.amazonSkus.join(', ')}
                            </div>
                          )}
                        </td>
                        <td className="px-3 py-2 text-slate-300">
                          {row.category || row.values?.category || '—'}
                        </td>
                        <td className="px-3 py-2 text-slate-200 font-mono whitespace-nowrap">
                          {row.price ? `₹${row.price}` : row.values?.price || '—'}
                        </td>
                        <td className="px-3 py-2 text-slate-400 max-w-[14rem] truncate" title={row.imageStatus || ''}>
                          {row.imageStatus || row.values?.images || '—'}
                        </td>
                        <td className="px-3 py-2">
                          <span
                            className={`inline-block px-2 py-0.5 rounded border text-[10px] font-semibold ${
                              ACTION_BADGE[row.action] || 'bg-slate-700 text-slate-200'
                            }`}
                          >
                            {row.action}
                          </span>
                        </td>
                        <td className="px-3 py-2 text-slate-300 max-w-xs">{row.message}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {/* Ambiguous & Unmatched Reports */}
          {((result.ambiguousRecords?.length ?? 0) > 0 || (result.unmatchedRecords?.length ?? 0) > 0) && (
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
              {(result.ambiguousRecords?.length ?? 0) > 0 && (
                <div className="admin-card p-4 border border-fuchsia-500/30 space-y-2">
                  <h3 className="text-xs font-semibold text-fuchsia-300 flex items-center gap-1.5">
                    <AlertTriangle className="w-4 h-4" /> Ambiguous / Shared SKU Conflicts ({result.ambiguousRecords!.length})
                  </h3>
                  <ul className="space-y-1 max-h-48 overflow-y-auto text-xs text-slate-300">
                    {result.ambiguousRecords!.slice(0, 50).map((c, idx) => (
                      <li key={idx}>
                        <span className="text-fuchsia-400 font-mono">Row {c.row}</span>
                        {c.sku ? ` [${c.sku}]` : ''}
                        {c.title ? ` (${c.title})` : ''}: {c.reason}
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              {(result.unmatchedRecords?.length ?? 0) > 0 && (
                <div className="admin-card p-4 border border-orange-500/30 space-y-2">
                  <h3 className="text-xs font-semibold text-orange-300 flex items-center gap-1.5">
                    <AlertTriangle className="w-4 h-4" /> Unmatched / Missing Amazon SKU Rows ({result.unmatchedRecords!.length})
                  </h3>
                  <ul className="space-y-1 max-h-48 overflow-y-auto text-xs text-slate-300">
                    {result.unmatchedRecords!.slice(0, 50).map((u, idx) => (
                      <li key={idx}>
                        <span className="text-orange-400 font-mono">Row {u.row}</span>
                        {u.sku ? ` [${u.sku}]` : ''}
                        {u.title ? ` (${u.title})` : ''}: {u.reason}
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
          )}

          {/* Validation Errors & Warnings */}
          {(result.errors.length > 0 || result.warnings.length > 0) && (
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
              {result.errors.length > 0 && (
                <div className="admin-card p-4 border border-rose-500/30 space-y-2">
                  <h3 className="text-xs font-semibold text-rose-300 flex items-center gap-1.5">
                    <XCircle className="w-4 h-4" /> Validation Errors ({result.errors.length})
                  </h3>
                  <ul className="space-y-1 max-h-48 overflow-y-auto text-xs text-slate-300">
                    {result.errors.slice(0, 40).map((e, idx) => (
                      <li key={idx}>
                        <span className="text-rose-400 font-mono">Row {e.row}</span>
                        {e.sku ? ` (${e.sku})` : ''}: {e.message}
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              {result.warnings.length > 0 && (
                <div className="admin-card p-4 border border-amber-500/30 space-y-2">
                  <h3 className="text-xs font-semibold text-amber-300 flex items-center gap-1.5">
                    <AlertTriangle className="w-4 h-4" /> Row Warnings ({result.warnings.length})
                  </h3>
                  <ul className="space-y-1 max-h-48 overflow-y-auto text-xs text-slate-300">
                    {result.warnings.slice(0, 40).map((w, idx) => (
                      <li key={idx}>
                        <span className="text-amber-400 font-mono">Row {w.row}</span>
                        {w.sku ? ` (${w.sku})` : ''}: {w.message}
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
          )}
        </div>
      )}

      {/* Step 3: Persistent Import History */}
      <div className="admin-card overflow-hidden">
        <div className="px-4 py-3 border-b border-slate-800 flex flex-col sm:flex-row sm:items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-semibold text-white">Committed Import History</h3>
            <p className="text-[11px] text-slate-400">
              Every executed import transaction is logged permanently with outcome counts and operator email.
            </p>
          </div>
          <select
            value={historyFilter}
            onChange={(e) => {
              setHistoryFilter(e.target.value);
              setHistoryPage(0);
            }}
            className="admin-input text-xs w-48"
          >
            <option value="">All Entities</option>
            {availableEntities.map((e) => (
              <option key={e.key} value={e.key}>
                {e.label}
              </option>
            ))}
          </select>
        </div>

        {historyLoading ? (
          <div className="p-8">
            <LoadingSpinner label="Loading import history..." />
          </div>
        ) : !historyData || historyData.content.length === 0 ? (
          <div className="p-8 text-center text-xs text-slate-400">
            No committed bulk imports recorded yet.
          </div>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="bg-slate-900/80 text-slate-400 uppercase text-[11px]">
                  <tr>
                    <th className="px-3 py-2.5">Date</th>
                    <th className="px-3 py-2.5">Entity</th>
                    <th className="px-3 py-2.5">Mode</th>
                    <th className="px-3 py-2.5">File</th>
                    <th className="px-3 py-2.5">Counts (C / U / S / F)</th>
                    <th className="px-3 py-2.5">Status</th>
                    <th className="px-3 py-2.5">Imported By</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/80">
                  {historyData.content.map((job) => (
                    <tr key={job.id} className="hover:bg-slate-800/40">
                      <td className="px-3 py-2 text-slate-300 whitespace-nowrap">{formatDateTime(job.createdAt)}</td>
                      <td className="px-3 py-2 text-white font-medium">{job.entityType}</td>
                      <td className="px-3 py-2 text-slate-300">{job.mode}</td>
                      <td className="px-3 py-2 text-slate-300 max-w-xs truncate" title={job.fileName}>
                        {job.fileName}
                      </td>
                      <td className="px-3 py-2 font-mono text-slate-200">
                        <span className="text-emerald-400">{job.createdCount}</span> /{' '}
                        <span className="text-sky-400">{job.updatedCount}</span> /{' '}
                        <span className="text-amber-400">{job.skippedCount}</span> /{' '}
                        <span className="text-rose-400">{job.failedCount}</span>
                      </td>
                      <td className="px-3 py-2">
                        <span
                          className={`inline-block px-2 py-0.5 rounded text-[10px] font-semibold ${
                            job.status === 'COMPLETED'
                              ? 'bg-emerald-500/15 text-emerald-300'
                              : job.status === 'PARTIAL'
                              ? 'bg-amber-500/15 text-amber-300'
                              : 'bg-rose-500/15 text-rose-300'
                          }`}
                        >
                          {job.status}
                        </span>
                      </td>
                      <td className="px-3 py-2 text-slate-400">{job.importedByEmail}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="p-3 border-t border-slate-800">
              <Pagination
                page={historyData.number}
                totalPages={historyData.totalPages}
                onPageChange={setHistoryPage}
              />
            </div>
          </>
        )}
      </div>
    </div>
  );
};
