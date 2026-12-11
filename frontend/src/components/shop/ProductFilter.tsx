import React, { useEffect, useState } from 'react';
import { Category } from '../../types';
import { Filter, RotateCcw, Search } from 'lucide-react';

export interface ShopFilters {
  categoryId: number | null;
  query: string;
  sort: string;
  minPrice: string;
  maxPrice: string;
  inStock: boolean;
}

interface ProductFilterProps {
  categories: Category[];
  filters: ShopFilters;
  onChange: (changes: Partial<ShopFilters>) => void;
  onReset: () => void;
}

export const SORT_OPTIONS = [
  { value: 'createdAt-desc', label: 'Newest Arrivals' },
  { value: 'price-asc', label: 'Price: Low to High' },
  { value: 'price-desc', label: 'Price: High to Low' },
  { value: 'name-asc', label: 'Alphabetical (A-Z)' },
];

export const ProductFilter: React.FC<ProductFilterProps> = ({ categories, filters, onChange, onReset }) => {
  // Local drafts so typing doesn't fire a request per keystroke; applied on submit.
  const [query, setQuery] = useState(filters.query);
  const [minPrice, setMinPrice] = useState(filters.minPrice);
  const [maxPrice, setMaxPrice] = useState(filters.maxPrice);

  useEffect(() => setQuery(filters.query), [filters.query]);
  useEffect(() => setMinPrice(filters.minPrice), [filters.minPrice]);
  useEffect(() => setMaxPrice(filters.maxPrice), [filters.maxPrice]);

  const applyText = (e: React.FormEvent) => {
    e.preventDefault();
    onChange({ query: query.trim(), minPrice, maxPrice });
  };

  const invalidRange = minPrice !== '' && maxPrice !== '' && Number(minPrice) > Number(maxPrice);

  return (
    <div className="bg-white rounded-2xl border border-[#E7D9C6] p-5 space-y-6 shadow-sm">
      <div className="flex items-center justify-between pb-3 border-b border-[#E7D9C6]">
        <h2 className="text-sm font-serif font-bold text-[#2C1A14] flex items-center gap-2">
          <Filter className="w-4 h-4 text-[#83281F]" aria-hidden="true" /> Filters
        </h2>
        <button onClick={onReset} className="text-xs text-[#8E786B] hover:text-[#83281F] flex items-center gap-1 transition-colors">
          <RotateCcw className="w-3 h-3" aria-hidden="true" /> Reset
        </button>
      </div>

      <form onSubmit={applyText} className="space-y-4" role="search">
        <div>
          <label htmlFor="shop-search" className="text-xs font-semibold text-[#2C1A14] uppercase tracking-wider mb-2 block">Search</label>
          <div className="relative">
            <input
              id="shop-search"
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Name, material or SKU"
              maxLength={100}
              className="w-full text-xs pl-8 pr-3 py-2 bg-[#FAF5EE] border border-[#E7D9C6] rounded-lg focus:outline-none focus:border-[#83281F] text-[#2C1A14]"
            />
            <Search className="w-3.5 h-3.5 text-[#8E786B] absolute left-2.5 top-2.5" aria-hidden="true" />
          </div>
        </div>

        <fieldset>
          <legend className="text-xs font-semibold text-[#2C1A14] uppercase tracking-wider mb-2">Price (₹)</legend>
          <div className="flex items-center gap-2">
            <label htmlFor="min-price" className="sr-only">Minimum price</label>
            <input id="min-price" type="number" min={0} inputMode="numeric" value={minPrice} onChange={(e) => setMinPrice(e.target.value)} placeholder="Min" className="w-full text-xs p-2 bg-[#FAF5EE] border border-[#E7D9C6] rounded-lg focus:outline-none focus:border-[#83281F] text-[#2C1A14]" />
            <span className="text-[#8E786B] text-xs">to</span>
            <label htmlFor="max-price" className="sr-only">Maximum price</label>
            <input id="max-price" type="number" min={0} inputMode="numeric" value={maxPrice} onChange={(e) => setMaxPrice(e.target.value)} placeholder="Max" className="w-full text-xs p-2 bg-[#FAF5EE] border border-[#E7D9C6] rounded-lg focus:outline-none focus:border-[#83281F] text-[#2C1A14]" />
          </div>
          {invalidRange && <p className="text-[11px] text-red-600 mt-1">Minimum is higher than maximum.</p>}
        </fieldset>

        <button type="submit" disabled={invalidRange} className="w-full bg-[#581612] hover:bg-[#46110D] text-white text-xs font-semibold py-2 rounded-lg transition-colors uppercase tracking-wider shadow-sm">
          Apply Filter
        </button>
      </form>

      <label className="flex items-center gap-2 text-xs font-medium text-[#2C1A14] cursor-pointer">
        <input type="checkbox" checked={filters.inStock} onChange={(e) => onChange({ inStock: e.target.checked })} className="accent-[#83281F]" />
        In stock only
      </label>

      <div>
        <h3 className="text-xs font-semibold text-[#2C1A14] uppercase tracking-wider mb-2">Categories</h3>
        <div className="space-y-1">
          <button
            onClick={() => onChange({ categoryId: null })}
            aria-pressed={filters.categoryId === null}
            className={`w-full text-left px-3 py-1.5 rounded-lg text-xs font-medium transition-colors ${
              filters.categoryId === null ? 'bg-[#FAF5EE] text-[#83281F] font-bold border-l-2 border-[#83281F]' : 'text-[#5A382C] hover:bg-[#FAF5EE]'
            }`}
          >
            All Categories
          </button>
          {categories.map((cat) => (
            <button
              key={cat.id}
              onClick={() => onChange({ categoryId: cat.id })}
              aria-pressed={filters.categoryId === cat.id}
              className={`w-full text-left px-3 py-1.5 rounded-lg text-xs font-medium transition-colors flex justify-between ${
                filters.categoryId === cat.id ? 'bg-[#FAF5EE] text-[#83281F] font-bold border-l-2 border-[#83281F]' : 'text-[#5A382C] hover:bg-[#FAF5EE]'
              }`}
            >
              <span>{cat.name}</span>
              {cat.productCount != null && <span className="text-[#8E786B]">{cat.productCount}</span>}
            </button>
          ))}
        </div>
      </div>

      <div>
        <label htmlFor="shop-sort" className="text-xs font-semibold text-[#2C1A14] uppercase tracking-wider mb-2 block">Sort By</label>
        <select
          id="shop-sort"
          value={filters.sort}
          onChange={(e) => onChange({ sort: e.target.value })}
          className="w-full text-xs bg-[#FAF5EE] border border-[#E7D9C6] rounded-lg p-2 font-medium focus:outline-none focus:border-[#83281F] text-[#2C1A14]"
        >
          {SORT_OPTIONS.map((o) => (
            <option key={o.value} value={o.value}>{o.label}</option>
          ))}
        </select>
      </div>
    </div>
  );
};
