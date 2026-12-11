import React from 'react';
import { Link } from 'react-router-dom';
import { ShieldCheck, Heart, Target, Award } from 'lucide-react';

export const About: React.FC = () => {
  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-10 space-y-12">
      <div className="bg-[#581612] text-[#FAF5EE] rounded-3xl p-8 sm:p-14 text-center max-w-3xl mx-auto space-y-4 shadow-xl border-2 border-[#83281F]">
        <div className="w-14 h-14 bg-[#FAF5EE] border-2 border-[#E2B857] rounded-full flex items-center justify-center mx-auto shadow-md p-2">
          <svg viewBox="0 0 40 40" className="w-full h-full text-[#83281F]" fill="currentColor">
            <circle cx="20" cy="20" r="18" fill="none" stroke="currentColor" strokeWidth="1.5" strokeDasharray="3 2" />
            <circle cx="20" cy="20" r="14" fill="none" stroke="currentColor" strokeWidth="1" />
            <polygon points="20,8 23,17 32,20 23,23 20,32 17,23 8,20 17,17" fill="currentColor" opacity="0.85" />
            <circle cx="20" cy="20" r="4" fill="#581612" />
          </svg>
        </div>
        <h1 className="font-heading text-3xl sm:text-5xl font-extrabold tracking-wide">
          Our Heritage &amp; Mission
        </h1>
        <p className="text-sm sm:text-base text-[#E7D9C6] leading-relaxed max-w-xl mx-auto">
          Bridging conscious patrons with skilled tribal artisans across Maharashtra and rural India through authentic GI certified folk art, dignified livelihoods, and cultural preservation.
        </p>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
        <div className="bg-white rounded-3xl border border-[#E7D9C6] p-7 shadow-sm space-y-3">
          <div className="w-12 h-12 rounded-xl bg-[#FAF5EE] text-[#83281F] border border-[#E7D9C6] flex items-center justify-center">
            <Target className="w-6 h-6" />
          </div>
          <h3 className="font-serif text-lg font-bold text-[#2C1A14]">Artisan Empowerment</h3>
          <p className="text-xs text-[#5A382C] leading-relaxed">
            Creating direct, transparent, and fair-trade income streams for indigenous Warli artists, women's self-help clusters, and rural pottery guilds.
          </p>
        </div>

        <div className="bg-white rounded-3xl border border-[#E7D9C6] p-7 shadow-sm space-y-3">
          <div className="w-12 h-12 rounded-xl bg-[#FAF5EE] text-[#83281F] border border-[#E7D9C6] flex items-center justify-center">
            <Heart className="w-6 h-6" />
          </div>
          <h3 className="font-serif text-lg font-bold text-[#2C1A14]">Cultural Preservation</h3>
          <p className="text-xs text-[#5A382C] leading-relaxed">
            Protecting ancient Warli tribal painting techniques dating back centuries, celebrating indigenous folk tales, harmony with nature, and human community.
          </p>
        </div>

        <div className="bg-white rounded-3xl border border-[#E7D9C6] p-7 shadow-sm space-y-3">
          <div className="w-12 h-12 rounded-xl bg-[#FAF5EE] text-[#83281F] border border-[#E7D9C6] flex items-center justify-center">
            <Award className="w-6 h-6" />
          </div>
          <h3 className="font-serif text-lg font-bold text-[#2C1A14]">GI Authenticity &amp; Trust</h3>
          <p className="text-xs text-[#5A382C] leading-relaxed">
            Every painting and handicraft is verified for authentic Geographical Indication (GI) heritage, ethical sourcing, and handcrafted fidelity. Explore our{" "}
            <Link to="/impact" className="text-[#83281F] font-bold underline">Impact Portal</Link>.
          </p>
        </div>
      </div>
    </div>
  );
};
