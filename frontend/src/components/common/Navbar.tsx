import React, { useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ShoppingBag, Heart, User as UserIcon, LogOut, Menu, X, Search, Sparkles, Award, Truck, Users } from 'lucide-react';
import { useAuthStore } from '../../store/useAuthStore';
import { useCartStore } from '../../store/useCartStore';
import { useWishlistStore } from '../../store/useWishlistStore';
import { axiosClient } from '../../api/axiosClient';
import { Announcement } from '../../types';

const NAV_LINKS = [
  { to: '/', label: 'Home', end: true },
  { to: '/shop', label: 'Shop Catalog' },
  { to: '/about', label: 'Our Story' },
  { to: '/stories', label: 'Artisans' },
  { to: '/impact', label: 'Impact Portal' },
  { to: '/campaigns', label: 'Campaigns' },
  { to: '/contact', label: 'Contact' },
];

export const Navbar: React.FC = () => {
  const { user, isAuthenticated, logout } = useAuthStore();
  const { cart, toggleCart } = useCartStore();
  const wishlistCount = useWishlistStore((s) => s.items.length);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const navigate = useNavigate();

  const { data: announcements } = useQuery<Announcement[]>({
    queryKey: ['announcements'],
    queryFn: async () => (await axiosClient.get('/announcements')).data.data,
    staleTime: 5 * 60 * 1000,
  });
  const banner = announcements?.[0];

  const cartItemCount = cart?.totalItems || 0;

  const handleSearchSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const q = searchQuery.trim();
    navigate(q ? `/shop?query=${encodeURIComponent(q)}` : '/shop');
    setSearchQuery('');
    setMobileMenuOpen(false);
  };

  const handleLogout = () => {
    logout();
    setMobileMenuOpen(false);
    navigate('/');
  };

  const linkClass = ({ isActive }: { isActive: boolean }) =>
    `relative text-xs lg:text-sm font-medium transition-colors py-1 ${
      isActive
        ? 'text-heritage-maroon-800 font-bold border-b-2 border-heritage-maroon-800'
        : 'text-heritage-espresso-800 hover:text-heritage-maroon-700'
    }`;

  return (
    <header className="sticky top-0 z-40 bg-[#FDFBF7] border-b border-[#EFE5D8] shadow-sm transition-all">
      {/* Top Announcement Bar - Deep Heritage Maroon */}
      <div className="bg-[#581612] text-[#FAF5EE] text-[11px] py-2 px-4 border-b border-[#4A110D]">
        <div className="max-w-7xl mx-auto flex flex-col md:flex-row items-center justify-between gap-2">
          {/* Left item */}
          <div className="flex items-center gap-1.5 font-medium tracking-wide">
            <Award className="w-3.5 h-3.5 text-[#E2B857] shrink-0" />
            <span>GI CERTIFIED WARLI PAINTINGS &amp; TRIBAL HANDICRAFTS</span>
          </div>

          {/* Center item / Dynamic Announcement */}
          <div className="hidden sm:flex items-center gap-2">
            <Truck className="w-3.5 h-3.5 text-[#E2B857] shrink-0" />
            <span>
              {banner ? (
                <>
                  <strong>{banner.title}:</strong> {banner.content}
                </>
              ) : (
                'FREE SHIPPING PAN INDIA &bull; 100% ARTISAN DIRECT'
              )}
            </span>
          </div>

          {/* Right item */}
          <div className="flex items-center gap-3 text-[10px] tracking-wider uppercase font-semibold text-[#E7D9C6]">
            <span className="hidden lg:inline-flex items-center gap-1">
              <Users className="w-3 h-3 text-[#E2B857]" />
              SUPPORTING ARTISANS &bull; PRESERVING HERITAGE
            </span>
            <span className="text-white/40">|</span>
            <span>EN / INR (₹)</span>
          </div>
        </div>
      </div>

      {/* Main Nav */}
      <nav className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 h-20 flex items-center justify-between gap-4" aria-label="Main">
        {/* Brand Logo - Warli Heritage */}
        <Link to="/" className="flex items-center gap-3 group">
          <div className="w-11 h-11 rounded-full bg-[#FAF5EE] border-2 border-[#83281F] flex items-center justify-center p-1.5 shadow-sm group-hover:scale-105 transition-transform">
            {/* Traditional Warli Sun/Emblem SVG */}
            <svg viewBox="0 0 40 40" className="w-full h-full text-[#83281F]" fill="currentColor">
              <circle cx="20" cy="20" r="18" fill="none" stroke="currentColor" strokeWidth="1.5" strokeDasharray="3 2" />
              <circle cx="20" cy="20" r="14" fill="none" stroke="currentColor" strokeWidth="1" />
              <polygon points="20,8 23,17 32,20 23,23 20,32 17,23 8,20 17,17" fill="currentColor" opacity="0.85" />
              <circle cx="20" cy="20" r="4" fill="#581612" />
            </svg>
          </div>
          <div className="flex flex-col">
            <span className="font-heading font-extrabold text-xl sm:text-2xl tracking-wide text-[#2C1A14] group-hover:text-[#83281F] transition-colors leading-tight">
              WARLI HERITAGE
            </span>
            <span className="text-[10px] uppercase tracking-[0.25em] text-[#83281F] font-bold leading-none">
              Art &bull; Culture &bull; Community
            </span>
          </div>
        </Link>

        {/* Desktop Nav Links */}
        <div className="hidden lg:flex items-center space-x-6 xl:space-x-8">
          {NAV_LINKS.map((l) => (
            <NavLink key={l.to} to={l.to} end={l.end} className={linkClass}>
              {l.label}
            </NavLink>
          ))}
        </div>

        {/* Quick Search */}
        <form onSubmit={handleSearchSubmit} className="hidden md:flex items-center relative max-w-xs w-full" role="search">
          <label htmlFor="nav-search" className="sr-only">Search products</label>
          <input
            id="nav-search"
            type="search"
            placeholder="Search handicrafts, paintings..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="w-full pl-9 pr-4 py-2 text-xs bg-[#FAF5EE] focus:bg-white border border-[#E7D9C6] focus:border-[#83281F] rounded-full outline-none transition-all placeholder:text-[#8E786B]"
          />
          <Search className="w-3.5 h-3.5 text-[#8E786B] absolute left-3" aria-hidden="true" />
        </form>

        {/* Action Controls */}
        <div className="flex items-center space-x-2 sm:space-x-4">
          {isAuthenticated && (
            <Link
              to="/wishlist"
              className="p-2 text-[#4D3025] hover:text-[#83281F] hover:bg-[#FAF5EE] rounded-full transition-colors relative"
              aria-label={`Wishlist (${wishlistCount} items)`}
            >
              <Heart className="w-5 h-5" />
              {wishlistCount > 0 && (
                <span className="absolute -top-1 -right-1 bg-[#83281F] text-white text-[10px] font-bold w-5 h-5 rounded-full flex items-center justify-center shadow-sm">
                  {wishlistCount}
                </span>
              )}
            </Link>
          )}

          <button
            onClick={toggleCart}
            className="p-2 text-[#4D3025] hover:text-[#83281F] hover:bg-[#FAF5EE] rounded-full transition-colors relative"
            aria-label={`Shopping cart (${cartItemCount} items)`}
          >
            <ShoppingBag className="w-5 h-5" />
            {cartItemCount > 0 && (
              <span className="absolute -top-1 -right-1 bg-[#581612] text-[#FAF5EE] text-[10px] font-bold w-5 h-5 rounded-full flex items-center justify-center shadow-sm ring-2 ring-[#FDFBF7]">
                {cartItemCount}
              </span>
            )}
          </button>

          {isAuthenticated ? (
            <div className="hidden sm:flex items-center space-x-2">
              <Link
                to="/profile"
                className="flex items-center gap-1.5 text-xs font-semibold text-[#2C1A14] hover:text-[#83281F] px-3 py-1.5 rounded-lg border border-[#E7D9C6] hover:border-[#83281F] transition-all bg-[#FAF5EE]"
              >
                <UserIcon className="w-4 h-4 text-[#83281F]" aria-hidden="true" />
                <span>{user?.firstName}</span>
              </Link>
              <button onClick={handleLogout} className="p-2 text-[#8E786B] hover:text-red-700 rounded-full transition-colors" aria-label="Sign out">
                <LogOut className="w-4 h-4" />
              </button>
            </div>
          ) : (
            <div className="hidden sm:flex items-center space-x-2">
              <Link
                to="/login"
                className="text-xs font-semibold text-[#2C1A14] hover:text-[#83281F] px-3.5 py-2 rounded-lg border border-[#E7D9C6] hover:border-[#83281F] transition-all bg-[#FAF5EE]"
              >
                Sign In
              </Link>
              <Link
                to="/register"
                className="text-xs font-semibold bg-[#581612] hover:bg-[#46110D] text-white px-4 py-2 rounded-lg shadow-sm transition-all"
              >
                Register
              </Link>
            </div>
          )}

          <button
            onClick={() => setMobileMenuOpen(!mobileMenuOpen)}
            className="lg:hidden p-2 text-[#4D3025] hover:text-[#2C1A14]"
            aria-label={mobileMenuOpen ? 'Close menu' : 'Open menu'}
            aria-expanded={mobileMenuOpen}
          >
            {mobileMenuOpen ? <X className="w-6 h-6" /> : <Menu className="w-6 h-6" />}
          </button>
        </div>
      </nav>

      {/* Mobile Drawer Navigation */}
      {mobileMenuOpen && (
        <div className="lg:hidden border-b border-[#EFE5D8] bg-[#FDFBF7] px-4 pt-3 pb-5 space-y-3">
          <form onSubmit={handleSearchSubmit} className="relative" role="search">
            <label htmlFor="mobile-search" className="sr-only">Search products</label>
            <input
              id="mobile-search"
              type="search"
              placeholder="Search handicrafts, paintings..."
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              className="w-full pl-9 pr-4 py-2 text-sm bg-[#FAF5EE] border border-[#E7D9C6] rounded-full outline-none"
            />
            <Search className="w-4 h-4 text-[#8E786B] absolute left-3 top-2.5" aria-hidden="true" />
          </form>
          {NAV_LINKS.map((l) => (
            <Link
              key={l.to}
              to={l.to}
              onClick={() => setMobileMenuOpen(false)}
              className="block text-sm font-medium text-[#2C1A14] hover:text-[#83281F] py-1.5"
            >
              {l.label}
            </Link>
          ))}
          <div className="pt-3 border-t border-[#EFE5D8] space-y-2">
            {isAuthenticated ? (
              <>
                <Link to="/profile" onClick={() => setMobileMenuOpen(false)} className="block text-sm font-medium text-[#2C1A14] py-1">
                  My Account &amp; Orders
                </Link>
                <Link to="/wishlist" onClick={() => setMobileMenuOpen(false)} className="block text-sm font-medium text-[#2C1A14] py-1">
                  Wishlist
                </Link>
                <button onClick={handleLogout} className="block text-sm font-medium text-red-700 py-1">
                  Sign out
                </button>
              </>
            ) : (
              <>
                <Link to="/login" onClick={() => setMobileMenuOpen(false)} className="block text-sm font-medium text-[#2C1A14] py-1">
                  Sign In
                </Link>
                <Link to="/register" onClick={() => setMobileMenuOpen(false)} className="block text-sm font-semibold text-[#83281F] py-1">
                  Register
                </Link>
              </>
            )}
          </div>
        </div>
      )}
    </header>
  );
};

