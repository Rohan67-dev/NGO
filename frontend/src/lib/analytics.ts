/* eslint-disable @typescript-eslint/no-explicit-any */
declare global {
  interface Window {
    dataLayer?: any[];
    gtag?: (...args: any[]) => void;
  }
}

const MEASUREMENT_ID = import.meta.env.VITE_GA4_MEASUREMENT_ID as string | undefined;
let initialized = false;

/** Initializes GA4 only when VITE_GA4_MEASUREMENT_ID is configured. Never sends PII. */
export const initAnalytics = (): void => {
  if (initialized || !MEASUREMENT_ID || typeof window === 'undefined') return;
  initialized = true;

  window.dataLayer = window.dataLayer || [];
  window.gtag = function gtag(...args: any[]) {
    window.dataLayer!.push(args);
  };
  window.gtag('js', new Date());
  window.gtag('config', MEASUREMENT_ID, { send_page_view: false, anonymize_ip: true });

  const script = document.createElement('script');
  script.async = true;
  script.src = `https://www.googletagmanager.com/gtag/js?id=${encodeURIComponent(MEASUREMENT_ID)}`;
  document.head.appendChild(script);
};

export const trackPageView = (path: string): void => {
  if (!MEASUREMENT_ID || !window.gtag) return;
  window.gtag('event', 'page_view', { page_path: path });
};

export const trackAddToCart = (item: { id: number | string; name: string; price: number; quantity: number }): void => {
  if (!MEASUREMENT_ID || !window.gtag) return;
  window.gtag('event', 'add_to_cart', {
    currency: 'INR',
    value: item.price * item.quantity,
    items: [{ item_id: String(item.id), item_name: item.name, price: item.price, quantity: item.quantity }],
  });
};

export const trackBeginCheckout = (value: number, itemCount: number): void => {
  if (!MEASUREMENT_ID || !window.gtag) return;
  window.gtag('event', 'begin_checkout', { currency: 'INR', value, item_count: itemCount });
};

export const trackPurchase = (orderNumber: string, value: number, items: Array<{ id: number | string; name: string; price: number; quantity: number }>): void => {
  if (!MEASUREMENT_ID || !window.gtag) return;
  window.gtag('event', 'purchase', {
    transaction_id: orderNumber,
    currency: 'INR',
    value,
    items: items.map((i) => ({ item_id: String(i.id), item_name: i.name, price: i.price, quantity: i.quantity })),
  });
};
