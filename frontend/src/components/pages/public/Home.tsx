import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { Heart, ArrowRight, Truck, ShieldCheck, RefreshCw, Headphones, Award, Users, Palette, Gift, Home as HomeIcon, Shirt, Sparkles, Star, Check } from 'lucide-react';
import { useQuery } from '@tanstack/react-query';
import { axiosClient } from '@/api/axiosClient';
import { Product, ImpactMetric, Campaign, ImpactStory } from '@/types';
import { ProductCard } from '@/components/shop/ProductCard';
import { useShopActions } from '@/hooks/useShopActions';
import { formatINR } from '@/lib/format';
import { toast } from '@/store/useToastStore';

// Artisanal categories matching reference screenshot
const CATEGORIES = [
  { id: 'paintings', name: 'Warli Paintings', slug: 'Warli+Paintings', icon: 'canvas' },
  { id: 'handicrafts', name: 'Tribal Handicrafts', slug: 'Tribal+Handicrafts', icon: 'pot' },
  { id: 'jewellery', name: 'Jewellery', slug: 'Jewellery', icon: 'necklace' },
  { id: 'homedecor', name: 'Home Decor', slug: 'Home+Decor', icon: 'decor' },
  { id: 'textiles', name: 'Textiles & Wear', slug: 'Textiles', icon: 'textile' },
  { id: 'utility', name: 'Textiles & Utility', slug: 'Utility', icon: 'basket' },
  { id: 'toys', name: 'Toys & Dolls', slug: 'Toys', icon: 'doll' },
  { id: 'gifts', name: 'Gift Items', slug: 'Gifts', icon: 'gift' },
  { id: 'corporate', name: 'Corporate Gifts', slug: 'Corporate+Gifts', icon: 'bag' },
];

// Testimonials matching reference screenshot
const TESTIMONIALS = [
  {
    quote: "The Warli painting I ordered is beautiful and authentic. Packaging was excellent and delivery was fast. Truly impressed!",
    name: "Ananya Deshmukh",
    city: "Pune, Maharashtra",
    avatar: "https://images.unsplash.com/photo-1544005313-94ddf0286df2?auto=format&fit=crop&q=80&w=160",
  },
  {
    quote: "Amazing collection of tribal handicrafts. You can feel the love and culture in every product. Highly recommended!",
    name: "Rohit Malhotra",
    city: "Bengaluru, Karnataka",
    avatar: "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&q=80&w=160",
  },
  {
    quote: "We ordered corporate gifts for our office. Everyone loved the unique and meaningful handcrafted items.",
    name: "Neha Sharma",
    city: "Delhi",
    avatar: "https://images.unsplash.com/photo-1494790108377-be9c29b29330?auto=format&fit=crop&q=80&w=160",
  },
];

// Helper to render Category SVG Motif
const CategoryIcon: React.FC<{ type: string }> = ({ type }) => {
  switch (type) {
    case 'canvas':
      return (
        <svg viewBox="0 0 48 48" className="w-10 h-10 text-[#83281F]" fill="none" stroke="currentColor" strokeWidth="1.5">
          <rect x="8" y="8" width="32" height="32" rx="3" stroke="currentColor" />
          <circle cx="24" cy="20" r="4" fill="currentColor" fillOpacity="0.2" />
          <path d="M12 36 L20 26 L26 31 L36 18" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      );
    case 'pot':
      return (
        <svg viewBox="0 0 48 48" className="w-10 h-10 text-[#83281F]" fill="none" stroke="currentColor" strokeWidth="1.5">
          <path d="M18 10 H30 M20 10 C20 18 10 22 10 32 C10 40 38 40 38 32 C38 22 28 18 28 10" strokeLinecap="round" />
          <line x1="16" y1="28" x2="32" y2="28" strokeDasharray="2 2" />
        </svg>
      );
    case 'necklace':
      return (
        <svg viewBox="0 0 48 48" className="w-10 h-10 text-[#83281F]" fill="none" stroke="currentColor" strokeWidth="1.5">
          <path d="M12 14 C12 28 36 28 36 14" strokeLinecap="round" />
          <circle cx="24" cy="28" r="4" fill="currentColor" fillOpacity="0.2" />
          <circle cx="18" cy="24" r="2.5" />
          <circle cx="30" cy="24" r="2.5" />
        </svg>
      );
    case 'decor':
      return (
        <svg viewBox="0 0 48 48" className="w-10 h-10 text-[#83281F]" fill="none" stroke="currentColor" strokeWidth="1.5">
          <line x1="24" y1="6" x2="24" y2="16" />
          <circle cx="24" cy="20" r="4" />
          <line x1="24" y1="24" x2="24" y2="34" />
          <path d="M18 34 H30 L28 42 H20 Z" fill="currentColor" fillOpacity="0.2" />
          <line x1="14" y1="12" x2="14" y2="26" strokeDasharray="2 2" />
          <line x1="34" y1="12" x2="34" y2="26" strokeDasharray="2 2" />
        </svg>
      );
    case 'textile':
      return (
        <svg viewBox="0 0 48 48" className="w-10 h-10 text-[#83281F]" fill="none" stroke="currentColor" strokeWidth="1.5">
          <path d="M12 12 L24 8 L36 12 L40 22 L32 24 L32 40 L16 40 L16 24 L8 22 Z" strokeLinecap="round" strokeLinejoin="round" />
          <line x1="24" y1="18" x2="24" y2="36" strokeDasharray="2 2" />
        </svg>
      );
    case 'basket':
      return (
        <svg viewBox="0 0 48 48" className="w-10 h-10 text-[#83281F]" fill="none" stroke="currentColor" strokeWidth="1.5">
          <ellipse cx="24" cy="18" rx="14" ry="5" />
          <path d="M10 18 L14 38 H34 L38 18" />
          <path d="M18 18 V38 M24 18 V38 M30 18 V38" strokeDasharray="2 2" />
        </svg>
      );
    case 'doll':
      return (
        <svg viewBox="0 0 48 48" className="w-10 h-10 text-[#83281F]" fill="none" stroke="currentColor" strokeWidth="1.5">
          <circle cx="24" cy="14" r="6" />
          <path d="M18 20 L10 38 H38 L30 20 Z" fill="currentColor" fillOpacity="0.15" />
          <line x1="24" y1="20" x2="24" y2="38" />
        </svg>
      );
    case 'gift':
      return (
        <svg viewBox="0 0 48 48" className="w-10 h-10 text-[#83281F]" fill="none" stroke="currentColor" strokeWidth="1.5">
          <rect x="10" y="20" width="28" height="20" rx="2" />
          <rect x="8" y="14" width="32" height="6" rx="2" />
          <line x1="24" y1="14" x2="24" y2="40" />
          <path d="M24 14 C20 8 14 10 18 14 C22 10 24 14 24 14 Z" strokeLinecap="round" />
          <path d="M24 14 C28 8 34 10 30 14 C26 10 24 14 24 14 Z" strokeLinecap="round" />
        </svg>
      );
    default:
      return (
        <svg viewBox="0 0 48 48" className="w-10 h-10 text-[#83281F]" fill="none" stroke="currentColor" strokeWidth="1.5">
          <rect x="12" y="16" width="24" height="24" rx="3" />
          <path d="M18 16 V12 C18 9 30 9 30 12 V16" />
        </svg>
      );
  }
};

export const Home: React.FC = () => {
  const [emailSub, setEmailSub] = useState('');
  const [subscribed, setSubscribed] = useState(false);

  // Fetch Featured Products
  const { data: featuredProducts } = useQuery<Product[]>({
    queryKey: ['featured-products'],
    queryFn: async () => {
      const res = await axiosClient.get('/products/featured');
      return res.data.data;
    },
  });

  // Fetch Impact Metrics from API
  const { data: impactMetrics } = useQuery<ImpactMetric[]>({
    queryKey: ['impact-metrics'],
    queryFn: async () => {
      const res = await axiosClient.get('/impact/metrics');
      return res.data.data;
    },
  });

  // Fetch Active Campaigns
  const { data: campaigns } = useQuery<Campaign[]>({
    queryKey: ['active-campaigns'],
    queryFn: async () => {
      const res = await axiosClient.get('/campaigns');
      return res.data.data;
    },
  });

  const { addToCart, toggleWishlist, pendingId } = useShopActions();
  const featuredCampaign = campaigns?.find((c) => c.featured) || campaigns?.[0];

  const handleSubscribe = (e: React.FormEvent) => {
    e.preventDefault();
    if (!emailSub.trim()) return;
    setSubscribed(true);
    toast.success('Thank you for subscribing to Warli Heritage!');
    setEmailSub('');
  };

  return (
    <div className="space-y-16 pb-20 bg-[#FAF5EE]">
      {/* ========================================================
          1. HERO SECTION (Artisan Composition & Typography)
      ======================================================== */}
      <section className="relative overflow-hidden bg-[#FAF5EE] pt-8 sm:pt-12 pb-14 border-b border-[#EFE5D8]">
        {/* Subtle traditional watermark motif */}
        <div className="absolute top-0 right-0 w-96 h-96 opacity-5 pointer-events-none select-none">
          <svg viewBox="0 0 100 100" className="w-full h-full text-[#83281F]" fill="currentColor">
            <circle cx="50" cy="50" r="45" fill="none" stroke="currentColor" strokeWidth="2" strokeDasharray="4 2" />
            <circle cx="50" cy="50" r="30" fill="none" stroke="currentColor" strokeWidth="1" />
            <circle cx="50" cy="50" r="15" fill="currentColor" opacity="0.3" />
          </svg>
        </div>

        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 relative z-10 grid grid-cols-1 lg:grid-cols-12 gap-10 lg:gap-8 items-center">
          {/* Left Text Block */}
          <div className="lg:col-span-6 space-y-6 text-center lg:text-left">
            <div className="space-y-2">
              <h1 className="font-heading font-extrabold text-4xl sm:text-5xl lg:text-6xl text-[#2C1A14] tracking-tight leading-[1.15]">
                Authentic Warli Art.
                <span className="block text-[#75201A] mt-1 font-serif">Timeless Heritage.</span>
              </h1>

              {/* Decorative tribal divider */}
              <div className="flex items-center justify-center lg:justify-start gap-3 py-1 text-[#83281F]">
                <span className="h-[1.5px] w-8 bg-[#83281F]/40" />
                <span className="text-xs">❖ ❖ ❖</span>
                <span className="h-[1.5px] w-8 bg-[#83281F]/40" />
              </div>
            </div>

            <p className="text-[#5A382C] text-base sm:text-lg max-w-xl mx-auto lg:mx-0 font-normal leading-relaxed">
              Explore GI certified Warli Paintings and tribal handicrafts made by skilled artisans keeping our ancient culture and indigenous stories alive.
            </p>

            {/* CTA Buttons */}
            <div className="flex flex-col sm:flex-row items-center justify-center lg:justify-start gap-4 pt-2">
              <Link
                to="/shop"
                className="w-full sm:w-auto bg-[#581612] hover:bg-[#46110D] text-[#FAF5EE] font-semibold px-8 py-3.5 rounded-lg shadow-md hover:shadow-lg transition-all flex items-center justify-center gap-2 text-sm tracking-wide"
              >
                <span>SHOP COLLECTION</span>
                <ArrowRight className="w-4 h-4" />
              </Link>
              <Link
                to="/about"
                className="w-full sm:w-auto bg-transparent hover:bg-[#F3EBDD] text-[#581612] border-2 border-[#581612] font-semibold px-7 py-3.5 rounded-lg transition-all flex items-center justify-center gap-2 text-sm tracking-wide"
              >
                <span>OUR STORY</span>
              </Link>
            </div>

            {/* 3 Trust Badges underneath */}
            <div className="pt-6 border-t border-[#E7D9C6] grid grid-cols-1 sm:grid-cols-3 gap-3 text-xs text-[#5A382C]">
              <div className="flex items-center justify-center lg:justify-start gap-2">
                <Award className="w-4 h-4 text-[#83281F] shrink-0" />
                <span className="font-medium">GI Certified Authentic Art</span>
              </div>
              <div className="flex items-center justify-center lg:justify-start gap-2">
                <Users className="w-4 h-4 text-[#83281F] shrink-0" />
                <span className="font-medium">Handmade by Tribal Artisans</span>
              </div>
              <div className="flex items-center justify-center lg:justify-start gap-2">
                <ShieldCheck className="w-4 h-4 text-[#83281F] shrink-0" />
                <span className="font-medium">100% Safe Payments</span>
              </div>
            </div>
          </div>

          {/* Right Showcase Photo Composition */}
          <div className="lg:col-span-6 relative mx-auto max-w-lg lg:max-w-none w-full">
            <div className="rounded-2xl overflow-hidden shadow-2xl border-4 border-[#E7D9C6] bg-white relative group">
              <img
                src="/hero_warli_art.png"
                alt="Warli Art Painting and Handcrafted Terracotta Pottery"
                className="w-full h-full object-cover group-hover:scale-102 transition-transform duration-700 aspect-[4/3]"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-[#2C1A14]/30 via-transparent to-transparent pointer-events-none" />
            </div>
          </div>
        </div>
      </section>

      {/* ========================================================
          2. VALUE PROPOSITIONS STRIP (4-Column White Card)
      ======================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="bg-white rounded-2xl border border-[#E7D9C6] p-6 shadow-sm grid grid-cols-2 lg:grid-cols-4 gap-6">
          <div className="flex items-center gap-3.5">
            <div className="w-11 h-11 rounded-xl bg-[#FAF5EE] text-[#83281F] flex items-center justify-center shrink-0 border border-[#E7D9C6]">
              <Truck className="w-5 h-5" />
            </div>
            <div>
              <h4 className="text-xs sm:text-sm font-bold text-[#2C1A14]">Free Shipping</h4>
              <p className="text-[11px] text-[#8E786B]">Across India</p>
            </div>
          </div>

          <div className="flex items-center gap-3.5">
            <div className="w-11 h-11 rounded-xl bg-[#FAF5EE] text-[#83281F] flex items-center justify-center shrink-0 border border-[#E7D9C6]">
              <ShieldCheck className="w-5 h-5" />
            </div>
            <div>
              <h4 className="text-xs sm:text-sm font-bold text-[#2C1A14]">Secure Payment</h4>
              <p className="text-[11px] text-[#8E786B]">100% Safe &amp; Secure</p>
            </div>
          </div>

          <div className="flex items-center gap-3.5">
            <div className="w-11 h-11 rounded-xl bg-[#FAF5EE] text-[#83281F] flex items-center justify-center shrink-0 border border-[#E7D9C6]">
              <RefreshCw className="w-5 h-5" />
            </div>
            <div>
              <h4 className="text-xs sm:text-sm font-bold text-[#2C1A14]">Easy Returns</h4>
              <p className="text-[11px] text-[#8E786B]">7 Days Return Policy</p>
            </div>
          </div>

          <div className="flex items-center gap-3.5">
            <div className="w-11 h-11 rounded-xl bg-[#FAF5EE] text-[#83281F] flex items-center justify-center shrink-0 border border-[#E7D9C6]">
              <Headphones className="w-5 h-5" />
            </div>
            <div>
              <h4 className="text-xs sm:text-sm font-bold text-[#2C1A14]">Customer Support</h4>
              <p className="text-[11px] text-[#8E786B]">We are here to help</p>
            </div>
          </div>
        </div>
      </section>

      {/* ========================================================
          3. SHOP BY CATEGORY SECTION
      ======================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="text-center max-w-xl mx-auto mb-10">
          <div className="flex items-center justify-center gap-3 text-[#83281F] mb-1">
            <span className="text-sm">🪔 ❖</span>
            <span className="h-[1px] w-12 bg-[#83281F]/40" />
            <h2 className="font-heading font-extrabold text-2xl sm:text-3xl text-[#2C1A14] tracking-wide inline">
              Shop by Category
            </h2>
            <span className="h-[1px] w-12 bg-[#83281F]/40" />
            <span className="text-sm">❖ 🪔</span>
          </div>
          <p className="text-xs text-[#8E786B]">Authentic handcrafted treasures categorized by traditional tribal craft</p>
        </div>

        <div className="grid grid-cols-3 sm:grid-cols-4 md:grid-cols-5 lg:grid-cols-9 gap-3 sm:gap-4">
          {CATEGORIES.map((cat) => (
            <Link
              key={cat.id}
              to={`/shop?category=${cat.slug}`}
              className="group bg-[#F7F1E7] hover:bg-[#EFE5D8] border border-[#E8DEC9] hover:border-[#83281F] rounded-2xl p-3 flex flex-col items-center justify-center text-center transition-all duration-300 shadow-sm hover:shadow-md hover:-translate-y-0.5"
            >
              <div className="w-14 h-14 rounded-xl bg-white/80 group-hover:bg-white flex items-center justify-center mb-2 shadow-xs transition-colors">
                <CategoryIcon type={cat.icon} />
              </div>
              <span className="text-[11px] font-semibold text-[#2C1A14] group-hover:text-[#83281F] transition-colors leading-tight line-clamp-2">
                {cat.name}
              </span>
            </Link>
          ))}
        </div>

        <div className="text-center mt-8">
          <Link
            to="/shop"
            className="inline-flex items-center gap-2 bg-[#581612] hover:bg-[#46110D] text-white text-xs font-semibold px-8 py-3 rounded-lg shadow-sm hover:shadow-md transition-all tracking-wider uppercase"
          >
            <span>VIEW ALL PRODUCTS</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>
      </section>

      {/* ========================================================
          4. BESTSELLERS SHOWCASE
      ======================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex items-center justify-between mb-8 pb-3 border-b border-[#E7D9C6]">
          <div className="flex items-center gap-3">
            <h2 className="font-heading font-extrabold text-2xl sm:text-3xl text-[#2C1A14]">
              Bestsellers
            </h2>
            <span className="hidden sm:inline-block h-[1px] w-24 bg-[#83281F]/30" />
          </div>
          <Link
            to="/shop"
            className="text-xs font-bold text-[#83281F] hover:text-[#581612] flex items-center gap-1 uppercase tracking-wider"
          >
            <span>VIEW ALL</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
          {featuredProducts && featuredProducts.length > 0 ? (
            featuredProducts.slice(0, 4).map((product) => (
              <ProductCard
                key={product.id}
                product={product}
                onAddToCart={(p) => addToCart(p)}
                onToggleWishlist={toggleWishlist}
                busy={pendingId === product.id}
              />
            ))
          ) : (
            <div className="col-span-4 text-center py-12 bg-white rounded-2xl border border-[#E7D9C6]">
              <p className="text-sm font-semibold text-[#8E786B]">Explore our curated catalog of authentic Warli paintings and handicrafts.</p>
              <Link to="/shop" className="btn-primary mt-4 inline-block px-6 py-2.5">
                Explore Full Shop Catalog
              </Link>
            </div>
          )}
        </div>
      </section>

      {/* ========================================================
          5. ARTISAN SPOTLIGHT ("Rooted in Tradition. Made with Love.")
      ======================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="bg-[#FAF5EE] rounded-3xl border-2 border-[#E7D9C6] p-6 sm:p-10 lg:p-12 shadow-sm grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-12 items-center">
          {/* Artisan Photo */}
          <div className="lg:col-span-5">
            <div className="rounded-2xl overflow-hidden shadow-xl border-4 border-white bg-white">
              <img
                src="/artisan_woman_warli.png"
                alt="Tribal artisan woman hand-painting authentic Warli art"
                className="w-full h-full object-cover aspect-[4/3] hover:scale-102 transition-transform duration-500"
              />
            </div>
          </div>

          {/* Artisan Text & Badges */}
          <div className="lg:col-span-7 space-y-5">
            <div className="space-y-1.5">
              <h3 className="font-heading font-extrabold text-3xl sm:text-4xl text-[#2C1A14]">
                Rooted in Tradition.
              </h3>
              <p className="font-serif font-bold text-2xl sm:text-3xl text-[#75201A]">
                Made with Love.
              </p>
            </div>

            <p className="text-[#5A382C] text-sm sm:text-base leading-relaxed">
              Every piece of art you see here is handcrafted by tribal artisans from Maharashtra. By bringing their creations to your home, you are helping preserve their art, culture and way of life while providing dignity and livelihood to their families.
            </p>

            <div className="pt-1">
              <Link
                to="/stories"
                className="inline-flex items-center gap-2 bg-[#581612] hover:bg-[#46110D] text-white text-xs font-semibold px-6 py-3 rounded-lg shadow-sm transition-all tracking-wider uppercase"
              >
                <span>MEET OUR ARTISANS</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </Link>
            </div>

            {/* 3 Value Pillars */}
            <div className="pt-4 border-t border-[#E7D9C6] grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div className="flex items-center gap-2.5">
                <div className="w-8 h-8 rounded-full bg-white text-[#83281F] border border-[#E7D9C6] flex items-center justify-center shrink-0">
                  <Palette className="w-4 h-4" />
                </div>
                <div className="text-[11px] leading-tight">
                  <strong className="block text-[#2C1A14]">100% Handmade</strong>
                  <span className="text-[#8E786B]">By Skilled Artisans</span>
                </div>
              </div>

              <div className="flex items-center gap-2.5">
                <div className="w-8 h-8 rounded-full bg-white text-[#83281F] border border-[#E7D9C6] flex items-center justify-center shrink-0">
                  <Award className="w-4 h-4" />
                </div>
                <div className="text-[11px] leading-tight">
                  <strong className="block text-[#2C1A14]">Preserving</strong>
                  <span className="text-[#8E786B]">Tribal Heritage</span>
                </div>
              </div>

              <div className="flex items-center gap-2.5">
                <div className="w-8 h-8 rounded-full bg-white text-[#83281F] border border-[#E7D9C6] flex items-center justify-center shrink-0">
                  <Users className="w-4 h-4" />
                </div>
                <div className="text-[11px] leading-tight">
                  <strong className="block text-[#2C1A14]">Empowering</strong>
                  <span className="text-[#8E786B]">Rural Communities</span>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* ========================================================
          6. FULL-WIDTH DEEP MAROON IMPACT STRIP
      ======================================================== */}
      <section className="w-full bg-[#581612] text-[#FAF5EE] py-12 relative overflow-hidden border-y-4 border-[#83281F]">
        {/* Warli silhouettes along border */}
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 grid grid-cols-2 md:grid-cols-4 gap-8 text-center items-center">
          <div className="flex flex-col items-center space-y-1">
            <Users className="w-8 h-8 text-[#E2B857] mb-1" />
            <span className="font-heading font-extrabold text-3xl sm:text-4xl text-white">250+</span>
            <span className="text-xs font-semibold text-[#E7D9C6]">Artisans Empowered</span>
          </div>

          <div className="flex flex-col items-center space-y-1">
            <Palette className="w-8 h-8 text-[#E2B857] mb-1" />
            <span className="font-heading font-extrabold text-3xl sm:text-4xl text-white">100+</span>
            <span className="text-xs font-semibold text-[#E7D9C6]">Unique Products</span>
          </div>

          <div className="flex flex-col items-center space-y-1">
            <Truck className="w-8 h-8 text-[#E2B857] mb-1" />
            <span className="font-heading font-extrabold text-3xl sm:text-4xl text-white">All India</span>
            <span className="text-xs font-semibold text-[#E7D9C6]">Delivery across the Country</span>
          </div>

          <div className="flex flex-col items-center space-y-1">
            <Heart className="w-8 h-8 text-[#E2B857] mb-1" />
            <span className="font-heading font-extrabold text-3xl sm:text-4xl text-white">Preserving</span>
            <span className="text-xs font-semibold text-[#E7D9C6]">Culture for Future Generations</span>
          </div>
        </div>
      </section>

      {/* ========================================================
          7. "LOVED BY OUR CUSTOMERS" (TESTIMONIALS)
      ======================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="text-center max-w-xl mx-auto mb-10">
          <div className="flex items-center justify-center gap-3 text-[#83281F] mb-1">
            <span className="text-sm">❖</span>
            <span className="h-[1px] w-12 bg-[#83281F]/40" />
            <h2 className="font-heading font-extrabold text-2xl sm:text-3xl text-[#2C1A14]">
              Loved by Our Customers
            </h2>
            <span className="h-[1px] w-12 bg-[#83281F]/40" />
            <span className="text-sm">❖</span>
          </div>
          <p className="text-xs text-[#8E786B]">Real experiences from patrons supporting rural artisanal craft</p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
          {TESTIMONIALS.map((t, idx) => (
            <div
              key={idx}
              className="bg-white rounded-2xl border border-[#E7D9C6] p-6 shadow-sm hover:shadow-md transition-all flex flex-col justify-between"
            >
              <div>
                <span className="font-serif text-3xl text-[#83281F] leading-none block mb-2 font-bold">&ldquo;</span>
                <p className="text-xs sm:text-sm text-[#5A382C] leading-relaxed italic mb-6">
                  {t.quote}
                </p>
              </div>

              <div className="flex items-center justify-between pt-4 border-t border-[#F3EBDD]">
                <div className="flex items-center gap-3">
                  <img
                    src={t.avatar}
                    alt={t.name}
                    className="w-10 h-10 rounded-full object-cover border border-[#E7D9C6]"
                  />
                  <div>
                    <h4 className="text-xs font-bold text-[#2C1A14]">{t.name}</h4>
                    <p className="text-[10px] text-[#8E786B]">{t.city}</p>
                  </div>
                </div>

                <div className="flex text-[#C68A36]">
                  {Array.from({ length: 5 }).map((_, i) => (
                    <Star key={i} className="w-3.5 h-3.5 fill-[#C68A36]" />
                  ))}
                </div>
              </div>
            </div>
          ))}
        </div>
      </section>

      {/* ========================================================
          8. STAY CONNECTED (NEWSLETTER BAR)
      ======================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="bg-[#F3EBDD] rounded-2xl border border-[#E7D9C6] p-6 sm:p-8 flex flex-col md:flex-row items-center justify-between gap-6 shadow-xs">
          {/* Left illustration & title */}
          <div className="flex items-center gap-4">
            {/* Warli Tree of Life SVG */}
            <div className="w-16 h-16 rounded-xl bg-white/70 flex items-center justify-center p-2 text-[#83281F] shrink-0 border border-[#E7D9C6]">
              <svg viewBox="0 0 40 40" className="w-full h-full" fill="currentColor">
                <line x1="20" y1="40" x2="20" y2="12" stroke="currentColor" strokeWidth="2.5" />
                <line x1="20" y1="24" x2="10" y2="16" stroke="currentColor" strokeWidth="2" />
                <line x1="20" y1="24" x2="30" y2="16" stroke="currentColor" strokeWidth="2" />
                <line x1="20" y1="18" x2="12" y2="10" stroke="currentColor" strokeWidth="2" />
                <line x1="20" y1="18" x2="28" y2="10" stroke="currentColor" strokeWidth="2" />
                <circle cx="20" cy="8" r="4" />
                <circle cx="10" cy="14" r="3" />
                <circle cx="30" cy="14" r="3" />
                <circle cx="12" cy="8" r="2.5" />
                <circle cx="28" cy="8" r="2.5" />
              </svg>
            </div>
            <div>
              <h3 className="font-heading font-bold text-lg sm:text-xl text-[#2C1A14]">Stay Connected</h3>
              <p className="text-xs text-[#5A382C]">Subscribe to get updates on new collections, artisan stories and exclusive offers.</p>
            </div>
          </div>

          {/* Right Input Form */}
          <form onSubmit={handleSubscribe} className="flex w-full md:w-auto items-center gap-2 max-w-md">
            <input
              type="email"
              placeholder="Enter your email address"
              value={emailSub}
              onChange={(e) => setEmailSub(e.target.value)}
              required
              className="px-4 py-2.5 text-xs bg-white border border-[#E7D9C6] rounded-lg focus:outline-none focus:border-[#83281F] text-[#2C1A14] placeholder:text-[#8E786B] flex-1 md:w-64"
            />
            <button
              type="submit"
              className="bg-[#581612] hover:bg-[#46110D] text-white text-xs font-semibold px-6 py-2.5 rounded-lg transition-colors shrink-0 shadow-sm uppercase tracking-wider"
            >
              SUBSCRIBE
            </button>
          </form>
        </div>
      </section>
    </div>
  );
};

