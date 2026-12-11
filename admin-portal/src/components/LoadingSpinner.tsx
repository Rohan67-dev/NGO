import React from 'react';
import { Loader2 } from 'lucide-react';

export const LoadingSpinner: React.FC<{ label?: string }> = ({ label = 'Loading data…' }) => (
  <div className="flex items-center justify-center gap-2.5 py-12 text-xs text-slate-400">
    <Loader2 className="w-5 h-5 animate-spin text-amber-500" />
    <span>{label}</span>
  </div>
);
