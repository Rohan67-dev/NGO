import React from 'react';

interface PaginationProps {
  page: number;
  totalPages: number;
  onPageChange: (page: number) => void;
}

export const Pagination: React.FC<PaginationProps> = ({ page, totalPages, onPageChange }) => {
  if (totalPages <= 1) return null;
  return (
    <div className="flex items-center justify-between text-xs text-slate-400 pt-2">
      <span>
        Page <strong className="text-slate-200">{page + 1}</strong> of <strong className="text-slate-200">{totalPages}</strong>
      </span>
      <div className="flex gap-2">
        <button
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
          className="admin-btn-secondary py-1.5 px-3 disabled:opacity-40"
        >
          Previous
        </button>
        <button
          disabled={page + 1 >= totalPages}
          onClick={() => onPageChange(page + 1)}
          className="admin-btn-secondary py-1.5 px-3 disabled:opacity-40"
        >
          Next
        </button>
      </div>
    </div>
  );
};
