import React, { useState } from 'react';
import { FileText, Globe, Wrench, GraduationCap, TrendingUp } from 'lucide-react';
import { ProjectDocsTab } from './operations/ProjectDocsTab';
import { ContentSeoTab } from './operations/ContentSeoTab';
import { ReviewsMaintenanceTab } from './operations/ReviewsMaintenanceTab';
import { TrainingTab } from './operations/TrainingTab';
import { AnnualRoiTab } from './operations/AnnualRoiTab';

type OpsTab = 'DOCS' | 'SEO' | 'MAINTENANCE' | 'TRAINING' | 'ROI';

const TABS: { key: OpsTab; label: string; icon: React.ComponentType<{ className?: string }> }[] = [
  { key: 'DOCS', label: 'Project Info & Docs', icon: FileText },
  { key: 'SEO', label: 'Content, SEO & Google', icon: Globe },
  { key: 'MAINTENANCE', label: 'Reviews & Maintenance', icon: Wrench },
  { key: 'TRAINING', label: 'Training & SOPs', icon: GraduationCap },
  { key: 'ROI', label: 'Yearly Performance & ROI', icon: TrendingUp },
];

export const WebsiteOperationsPage: React.FC = () => {
  const [tab, setTab] = useState<OpsTab>('DOCS');

  return (
    <div className="space-y-6">
      <div>
        <p className="text-[10px] uppercase tracking-[0.2em] text-amber-400 font-bold">R&amp;R Governance</p>
        <h1 className="font-heading text-2xl font-bold text-white">Website Operations &amp; Maintenance</h1>
        <p className="text-xs text-slate-400 mt-1">
          Manage project documentation, storefront SEO &amp; Google feed readiness, design reviews, quality/security maintenance, NGO training materials, and yearly ROI reports.
        </p>
      </div>

      <div className="flex flex-wrap gap-2 border-b border-slate-800 pb-3">
        {TABS.map((t) => {
          const Icon = t.icon;
          const active = tab === t.key;
          return (
            <button
              key={t.key}
              onClick={() => setTab(t.key)}
              className={`flex items-center gap-2 px-3.5 py-2 rounded-xl text-xs font-semibold transition-colors ${
                active
                  ? 'bg-amber-500 text-slate-950 font-bold'
                  : 'bg-slate-900 border border-slate-800 text-slate-300 hover:text-white'
              }`}
            >
              <Icon className="w-3.5 h-3.5" />
              <span>{t.label}</span>
            </button>
          );
        })}
      </div>

      {tab === 'DOCS' && <ProjectDocsTab />}
      {tab === 'SEO' && <ContentSeoTab />}
      {tab === 'MAINTENANCE' && <ReviewsMaintenanceTab />}
      {tab === 'TRAINING' && <TrainingTab />}
      {tab === 'ROI' && <AnnualRoiTab />}
    </div>
  );
};
