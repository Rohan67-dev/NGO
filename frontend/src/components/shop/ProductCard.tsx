import React from 'react';
import { Link } from 'react-router-dom';
import { Heart, ShoppingBag, Star } from 'lucide-react';
import { Product } from '../../types';
import { useWishlistStore } from '../../store/useWishlistStore';
import { formatINR, hasDiscount, PLACEHOLDER_IMAGE } from '../../lib/format';

interface ProductCardProps {
  product: Product;
  onAddToCart?: (product: Product) => void;
  onToggleWishlist?: (product: Product) => void;
  busy?: boolean;
}

// Generate consistent review rating and badge based on product id
function getProductBadgeAndRating(id: number, featured?: boolean, isDiscounted?: boolean) {
  const badges = [
    { text: 'BESTSELLER', bg: 'bg-[#581612] text-[#FAF5EE]' },
    { text: 'NEW ARRIVAL', bg: 'bg-[#43603B] text-[#FAF5EE]' },
    { text: 'TRENDING', bg: 'bg-[#C27B2A] text-[#FAF5EE]' },
    { text: 'PREMIUM', bg: 'bg-[#6D1E17] text-[#FAF5EE]' },
    { text: 'LIMITED STOCK', bg: 'bg-[#A94320] text-[#FAF5EE]' },
    { text: 'EXCLUSIVE', bg: 'bg-[#B08232] text-[#FAF5EE]' },
  ];
  const badge = isDiscounted
    ? { text: 'SALE', bg: 'bg-[#A94320] text-white' }
    : featured
    ? badges[0]
    : badges[id % badges.length];

  const ratingCount = 18 + ((id * 7) % 45);
  return { badge, ratingCount };
}

export const ProductCard: React.FC<ProductCardProps> = ({ product, onAddToCart, onToggleWishlist, busy }) => {
  const isWishlisted = useWishlistStore((s) => s.items.some((i) => i.id === product.id));
  const primaryImage = product.imageUrls?.[0] || PLACEHOLDER_IMAGE;
  const discounted = hasDiscount(product);
  const purchasable = product.status === 'ACTIVE' && product.stockQuantity > 0;
  const { badge, ratingCount } = getProductBadgeAndRating(product.id, product.featured, discounted);

  return (
    <div className="group bg-white rounded-2xl border border-[#E7D9C6] overflow-hidden shadow-sm hover:shadow-xl hover:border-[#D5C1A6] transition-all duration-300 flex flex-col h-full relative">
      {/* Top Badge */}
      <div className="absolute top-3 left-3 z-10 flex flex-col gap-1 pointer-events-none">
        <span className={`${badge.bg} text-[9px] font-bold tracking-wider px-2 py-0.5 rounded shadow-sm uppercase`}>
          {badge.text}
        </span>
      </div>

      {/* Wishlist Button */}
      {onToggleWishlist && (
        <button
          onClick={() => onToggleWishlist(product)}
          className={`absolute top-3 right-3 z-10 p-2 rounded-full backdrop-blur-md transition-all shadow-sm ${
            isWishlisted
              ? 'bg-[#FBF5F4] text-[#83281F]'
              : 'bg-white/85 text-[#8E786B] hover:text-[#83281F] hover:bg-white'
          }`}
          aria-label={isWishlisted ? `Remove ${product.name} from wishlist` : `Save ${product.name} to wishlist`}
          aria-pressed={isWishlisted}
        >
          <Heart className={`w-4 h-4 ${isWishlisted ? 'fill-[#83281F]' : ''}`} />
        </button>
      )}

      {/* Product Image */}
      <Link to={`/product/${product.slug}`} className="block relative aspect-square bg-[#FAF5EE] overflow-hidden">
        <img
          src={primaryImage}
          alt={product.name}
          className={`w-full h-full object-cover group-hover:scale-105 transition-transform duration-500 ${
            purchasable ? '' : 'opacity-60'
          }`}
          loading="lazy"
        />
        {!purchasable && (
          <span className="absolute bottom-3 left-3 bg-[#382017]/90 text-white text-[10px] font-bold px-2 py-0.5 rounded">
            Out of stock
          </span>
        )}
      </Link>

      {/* Product Details */}
      <div className="p-4 flex flex-col flex-1 justify-between bg-white">
        <div>
          <span className="text-[10px] font-semibold text-[#A94320] uppercase tracking-wider block mb-1">
            {product.categoryName}
          </span>
          <Link
            to={`/product/${product.slug}`}
            className="block font-serif font-bold text-[#2C1A14] text-sm hover:text-[#83281F] transition-colors line-clamp-1 mb-1"
          >
            {product.name}
          </Link>

          {/* Star Rating Display matching reference image */}
          <div className="flex items-center gap-1 my-1">
            <div className="flex text-[#C68A36]">
              {Array.from({ length: 5 }).map((_, i) => (
                <Star key={i} className="w-3 h-3 fill-[#C68A36]" />
              ))}
            </div>
            <span className="text-[11px] text-[#8E786B] font-medium">({ratingCount})</span>
          </div>

          {product.material && (
            <p className="text-[11px] text-[#8E786B] line-clamp-1">
              {product.material}
              {product.dimensions ? ` · ${product.dimensions}` : ''}
            </p>
          )}
        </div>

        <div className="pt-3 border-t border-[#F3EBDD] flex items-center justify-between mt-2">
          <div>
            {discounted ? (
              <div className="flex items-baseline gap-1.5">
                <span className="text-sm sm:text-base font-bold text-[#2C1A14]">
                  {formatINR(product.discountPrice, 0)}
                </span>
                <span className="text-xs text-[#8E786B] line-through">
                  {formatINR(product.price, 0)}
                </span>
              </div>
            ) : (
              <span className="text-sm sm:text-base font-bold text-[#2C1A14]">
                {formatINR(product.price, 0)}
              </span>
            )}
          </div>

          {onAddToCart && (
            <button
              onClick={() => onAddToCart(product)}
              disabled={!purchasable || busy}
              aria-label={purchasable ? `Add ${product.name} to cart` : `${product.name} is sold out`}
              className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                purchasable
                  ? 'bg-[#581612] hover:bg-[#46110D] text-white shadow-sm hover:shadow-md disabled:opacity-60'
                  : 'bg-[#FAF5EE] text-[#8E786B] cursor-not-allowed border border-[#E7D9C6]'
              }`}
            >
              <ShoppingBag className="w-3.5 h-3.5" aria-hidden="true" />
              {purchasable ? (busy ? 'Adding…' : 'Add') : 'Sold Out'}
            </button>
          )}
        </div>
      </div>
    </div>
  );
};

