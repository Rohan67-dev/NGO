import React from 'react';
import { Link } from 'react-router-dom';
import { Heart, Instagram, Facebook, Youtube, Phone, Mail, MapPin } from 'lucide-react';
import { useSiteInfo } from '../../hooks/useSiteInfo';

export const Footer: React.FC = () => {
  const { data: site } = useSiteInfo();

  return (
    <footer className="bg-[#46110D] text-[#E7D9C6] pt-14 pb-8 mt-auto border-t-4 border-[#83281F]">
      {/* Decorative Warli Border Motif */}
      <div className="w-full overflow-hidden h-3 bg-[#380C09] opacity-75 mb-10 flex items-center justify-around text-[#A94320] text-xs select-none">
        {Array.from({ length: 30 }).map((_, i) => (
          <span key={i} className="tracking-widest">▲ ▼ ▲</span>
        ))}
      </div>

      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 grid grid-cols-1 md:grid-cols-2 lg:grid-cols-5 gap-8 mb-12">
        {/* Brand & Mission Column */}
        <div className="space-y-4 lg:col-span-2">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-full bg-[#FAF5EE] border-2 border-[#E2B857] flex items-center justify-center p-1 shadow-sm">
              <svg viewBox="0 0 40 40" className="w-full h-full text-[#83281F]" fill="currentColor">
                <circle cx="20" cy="20" r="18" fill="none" stroke="currentColor" strokeWidth="1.5" strokeDasharray="3 2" />
                <circle cx="20" cy="20" r="14" fill="none" stroke="currentColor" strokeWidth="1" />
                <polygon points="20,8 23,17 32,20 23,23 20,32 17,23 8,20 17,17" fill="currentColor" opacity="0.85" />
                <circle cx="20" cy="20" r="4" fill="#581612" />
              </svg>
            </div>
            <div>
              <span className="font-heading font-extrabold text-xl text-[#FAF5EE] tracking-wide block leading-none">
                WARLI HERITAGE
              </span>
              <span className="text-[10px] tracking-[0.2em] text-[#E2B857] uppercase font-semibold">
                Art &bull; Culture &bull; Community
              </span>
            </div>
          </div>

          <p className="text-xs text-[#D5C1A6] leading-relaxed max-w-sm">
            Celebrating authentic Warli art and tribal handicrafts. Empowering skilled rural artisans, preserving ancient indigenous techniques, and bringing timeless heritage to homes across the globe.
          </p>

          {/* Warli Silhouette Figures Illustration */}
          <div className="flex items-center gap-4 py-2 opacity-80">
            <svg viewBox="0 0 240 32" className="w-48 h-8 text-[#E2B857]" fill="currentColor">
              {/* Dancing Warli figures */}
              <circle cx="20" cy="8" r="4" />
              <polygon points="20,12 14,22 26,22" />
              <polygon points="20,22 14,32 26,32" />
              <line x1="14" y1="16" x2="6" y2="10" stroke="currentColor" strokeWidth="2" />
              <line x1="26" y1="16" x2="34" y2="10" stroke="currentColor" strokeWidth="2" />

              <circle cx="60" cy="8" r="4" />
              <polygon points="60,12 54,22 66,22" />
              <polygon points="60,22 54,32 66,32" />
              <line x1="54" y1="16" x2="46" y2="24" stroke="currentColor" strokeWidth="2" />
              <line x1="66" y1="16" x2="74" y2="24" stroke="currentColor" strokeWidth="2" />

              <circle cx="100" cy="8" r="4" />
              <polygon points="100,12 94,22 106,22" />
              <polygon points="100,22 94,32 106,32" />
              <line x1="94" y1="16" x2="86" y2="10" stroke="currentColor" strokeWidth="2" />
              <line x1="106" y1="16" x2="114" y2="10" stroke="currentColor" strokeWidth="2" />

              <circle cx="140" cy="8" r="4" />
              <polygon points="140,12 134,22 146,22" />
              <polygon points="140,22 134,32 146,32" />
              <line x1="134" y1="16" x2="126" y2="24" stroke="currentColor" strokeWidth="2" />
              <line x1="146" y1="16" x2="154" y2="24" stroke="currentColor" strokeWidth="2" />

              <circle cx="180" cy="8" r="4" />
              <polygon points="180,12 174,22 186,22" />
              <polygon points="180,22 174,32 186,32" />
              <line x1="174" y1="16" x2="166" y2="10" stroke="currentColor" strokeWidth="2" />
              <line x1="186" y1="16" x2="194" y2="10" stroke="currentColor" strokeWidth="2" />
            </svg>
          </div>

          <div className="text-xs text-[#E2B857] font-semibold flex items-center gap-1.5 pt-1">
            <Heart className="w-3.5 h-3.5 fill-[#E2B857]" aria-hidden="true" />
            <span>Handmade with Love &bull; 100% Ethical Sourcing</span>
          </div>
        </div>

        {/* Quick Links */}
        <div>
          <h2 className="text-[#FAF5EE] font-serif text-sm font-bold mb-4 tracking-wider uppercase border-b border-[#5C1713] pb-1">
            Quick Links
          </h2>
          <ul className="space-y-2.5 text-xs text-[#D5C1A6]">
            <li><Link to="/" className="hover:text-[#FAF5EE] transition-colors">Home</Link></li>
            <li><Link to="/shop" className="hover:text-[#FAF5EE] transition-colors">Shop Catalog</Link></li>
            <li><Link to="/about" className="hover:text-[#FAF5EE] transition-colors">Our Story</Link></li>
            <li><Link to="/stories" className="hover:text-[#FAF5EE] transition-colors">Artisans</Link></li>
            <li><Link to="/impact" className="hover:text-[#FAF5EE] transition-colors">GI Certification</Link></li>
            <li><Link to="/stories" className="hover:text-[#FAF5EE] transition-colors">Stories &amp; Blog</Link></li>
            <li><Link to="/contact" className="hover:text-[#FAF5EE] transition-colors">Contact</Link></li>
          </ul>
        </div>

        {/* Customer Service */}
        <div>
          <h2 className="text-[#FAF5EE] font-serif text-sm font-bold mb-4 tracking-wider uppercase border-b border-[#5C1713] pb-1">
            Customer Service
          </h2>
          <ul className="space-y-2.5 text-xs text-[#D5C1A6]">
            <li><Link to="/policies/shipping" className="hover:text-[#FAF5EE] transition-colors">Shipping Policy</Link></li>
            <li><Link to="/policies/shipping" className="hover:text-[#FAF5EE] transition-colors">Return &amp; Refund Policy</Link></li>
            <li><Link to="/policies/terms" className="hover:text-[#FAF5EE] transition-colors">Terms &amp; Conditions</Link></li>
            <li><Link to="/policies/privacy" className="hover:text-[#FAF5EE] transition-colors">Privacy Policy</Link></li>
            <li><Link to="/contact" className="hover:text-[#FAF5EE] transition-colors">Help &amp; FAQ</Link></li>
          </ul>

          <div className="mt-5 pt-3 border-t border-[#5C1713] space-y-1.5 text-[11px] text-[#D5C1A6]">
            {site?.email && (
              <a href={`mailto:${site.email}`} className="flex items-center gap-2 hover:text-[#FAF5EE]">
                <Mail className="w-3.5 h-3.5 text-[#E2B857] shrink-0" />
                <span>{site.email}</span>
              </a>
            )}
            {site?.phone && (
              <a href={`tel:${site.phone.replace(/\s/g, '')}`} className="flex items-center gap-2 hover:text-[#FAF5EE]">
                <Phone className="w-3.5 h-3.5 text-[#E2B857] shrink-0" />
                <span>{site.phone}</span>
              </a>
            )}
          </div>
        </div>

        {/* Categories & Payments Column */}
        <div className="space-y-4">
          <div>
            <h2 className="text-[#FAF5EE] font-serif text-sm font-bold mb-4 tracking-wider uppercase border-b border-[#5C1713] pb-1">
              Categories
            </h2>
            <ul className="space-y-2 text-xs text-[#D5C1A6]">
              <li><Link to="/shop?category=Paintings" className="hover:text-[#FAF5EE] transition-colors">Warli Paintings</Link></li>
              <li><Link to="/shop?category=Handicrafts" className="hover:text-[#FAF5EE] transition-colors">Tribal Handicrafts</Link></li>
              <li><Link to="/shop?category=Jewellery" className="hover:text-[#FAF5EE] transition-colors">Tribal Jewellery</Link></li>
              <li><Link to="/shop?category=Home+Decor" className="hover:text-[#FAF5EE] transition-colors">Home Decor &amp; Pottery</Link></li>
              <li><Link to="/shop?category=Textiles" className="hover:text-[#FAF5EE] transition-colors">Textiles &amp; Wear</Link></li>
            </ul>
          </div>

          <div>
            <h3 className="text-[#FAF5EE] text-xs font-bold uppercase tracking-wider mb-2">We Accept</h3>
            <div className="flex flex-wrap items-center gap-1.5">
              <span className="bg-[#FAF5EE] text-[#46110D] text-[10px] font-bold px-2 py-0.5 rounded">UPI</span>
              <span className="bg-[#FAF5EE] text-[#1A1F71] text-[10px] font-bold px-2 py-0.5 rounded">VISA</span>
              <span className="bg-[#FAF5EE] text-[#EB001B] text-[10px] font-bold px-2 py-0.5 rounded">MasterCard</span>
              <span className="bg-[#FAF5EE] text-[#097939] text-[10px] font-bold px-2 py-0.5 rounded">RuPay</span>
            </div>
          </div>

          <div>
            <h3 className="text-[#FAF5EE] text-xs font-bold uppercase tracking-wider mb-2">Follow Us</h3>
            <div className="flex items-center gap-3 text-[#D5C1A6]">
              <a href="#" className="p-1.5 rounded-full bg-[#5C1713] hover:text-[#FAF5EE] hover:bg-[#83281F] transition-colors" aria-label="Facebook">
                <Facebook className="w-3.5 h-3.5" />
              </a>
              <a href="#" className="p-1.5 rounded-full bg-[#5C1713] hover:text-[#FAF5EE] hover:bg-[#83281F] transition-colors" aria-label="Instagram">
                <Instagram className="w-3.5 h-3.5" />
              </a>
              <a href="#" className="p-1.5 rounded-full bg-[#5C1713] hover:text-[#FAF5EE] hover:bg-[#83281F] transition-colors" aria-label="YouTube">
                <Youtube className="w-3.5 h-3.5" />
              </a>
            </div>
          </div>
        </div>
      </div>

      {/* Bottom Legal & Made in India */}
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 border-t border-[#5C1713] pt-6 flex flex-col sm:flex-row items-center justify-between text-xs text-[#D5C1A6]/80 gap-4">
        <p>&copy; {new Date().getFullYear()} {site?.name || 'Warli Heritage'}. All Rights Reserved.</p>
        <div className="flex items-center gap-2 font-medium text-[#FAF5EE]">
          <span>Proudly Made in India</span>
          <span className="text-red-400">❤️</span>
        </div>
      </div>
    </footer>
  );
};

