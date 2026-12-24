import React from 'react';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { vi } from 'vitest';
import { Contact } from './pages/public/Contact';
import { CartDrawer } from './cart/CartDrawer';
import { Checkout } from './pages/customer/Checkout';
import { useAuthStore } from '../store/useAuthStore';
import { useCartStore } from '../store/useCartStore';
import { axiosClient } from '../api/axiosClient';
import { Cart, User } from '../types';

const customerUser: User = {
  id: 11,
  firstName: 'Asha',
  lastName: 'Patil',
  email: 'asha@test.org',
  phone: '+91 90000 11111',
  role: 'CUSTOMER',
  active: true,
  createdAt: '',
};

const renderApp = (ui: React.ReactNode, route = '/') => {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[route]}>{ui}</MemoryRouter>
    </QueryClientProvider>
  );
};

describe('QA Flow: CartDrawer, Checkout, and Contact Form', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    act(() => {
      useAuthStore.getState().logout();
      useCartStore.setState({ cart: null, isOpen: false });
    });
  });

  it('CartDrawer updates item quantity, removes item, and keeps totals synced', async () => {
    useAuthStore.getState().setAuth(customerUser, 'tok');
    const initialCart: Cart = {
      id: 1,
      userId: 11,
      totalItems: 2,
      subtotal: 800,
      shippingAmount: 99,
      taxAmount: 40,
      taxRatePercent: 5,
      totalAmount: 939,
      freeShippingThreshold: 999,
      hasUnavailableItems: false,
      items: [
        {
          id: 101,
          productId: 5,
          productName: 'Warli Terracotta Mug',
          productSlug: 'warli-mug',
          price: 450,
          discountPrice: 400,
          unitPrice: 400,
          quantity: 2,
          stockQuantity: 10,
          available: true,
          itemTotal: 800,
        },
      ],
    };

    const incrementedCart: Cart = {
      ...initialCart,
      totalItems: 3,
      subtotal: 1200,
      shippingAmount: 0,
      taxAmount: 60,
      totalAmount: 1260,
      items: [{ ...initialCart.items[0], quantity: 3, itemTotal: 1200 }],
    };

    const emptiedCart: Cart = {
      ...initialCart,
      totalItems: 0,
      subtotal: 0,
      shippingAmount: 0,
      taxAmount: 0,
      totalAmount: 0,
      items: [],
    };

    const putSpy = vi.spyOn(axiosClient, 'put').mockResolvedValue({ data: { data: incrementedCart } });
    const delSpy = vi.spyOn(axiosClient, 'delete').mockResolvedValue({ data: { data: emptiedCart } });

    useCartStore.setState({ cart: initialCart, isOpen: true });
    renderApp(<CartDrawer />);

    expect(screen.getAllByText('₹800.00').length).toBeGreaterThanOrEqual(2);
    await userEvent.click(screen.getByRole('button', { name: /Increase quantity of Warli Terracotta Mug/i }));

    await waitFor(() => expect(putSpy).toHaveBeenCalledWith('/cart/items/101', null, { params: { quantity: 3 } }));
    expect(screen.getByText('₹1,260.00')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: /Remove Warli Terracotta Mug from cart/i }));
    await waitFor(() => expect(delSpy).toHaveBeenCalledWith('/cart/items/101'));
    expect(screen.getByText(/Your cart is empty/i)).toBeInTheDocument();
  });

  it('Checkout displays payment unavailable warning safely when online payments are disabled', async () => {
    useAuthStore.getState().setAuth(customerUser, 'tok');
    const cart: Cart = {
      id: 1,
      userId: 11,
      totalItems: 1,
      subtotal: 500,
      shippingAmount: 99,
      taxAmount: 25,
      taxRatePercent: 5,
      totalAmount: 624,
      freeShippingThreshold: 999,
      hasUnavailableItems: false,
      items: [
        {
          id: 101,
          productId: 5,
          productName: 'Bamboo Basket',
          productSlug: 'bamboo-basket',
          price: 500,
          unitPrice: 500,
          quantity: 1,
          stockQuantity: 4,
          available: true,
          itemTotal: 500,
        },
      ],
    };
    useCartStore.setState({ cart, isOpen: false });

    vi.spyOn(axiosClient, 'get').mockImplementation(async (url: string) => {
      if (url === '/cart') return { data: { data: cart } };
      if (url === '/addresses') return { data: { data: [] } };
      if (url === '/payments/config') return { data: { data: { onlinePaymentAvailable: false } } };
      return { data: { data: null } };
    });

    renderApp(
      <Routes>
        <Route path="/checkout" element={<Checkout />} />
      </Routes>,
      '/checkout'
    );

    expect(await screen.findByText(/Online payment has not been enabled on this store yet/i)).toBeInTheDocument();
  });

  it('Contact page submits customer query to /contact and renders confirmation', async () => {
    vi.spyOn(axiosClient, 'get').mockResolvedValue({ data: { data: { email: 'care@ngo.org', phone: '+91 99999 00000', address: 'Mumbai' } } });
    const postSpy = vi.spyOn(axiosClient, 'post').mockResolvedValue({ data: { success: true } });

    const { container } = renderApp(<Contact />);
    const inputs = container.querySelectorAll('form input');
    const textarea = container.querySelector('form textarea')!;

    await userEvent.type(inputs[0], 'Rohan Verma');
    await userEvent.type(inputs[1], 'rohan@example.org');
    await userEvent.type(inputs[3], 'Order tracking query');
    await userEvent.type(textarea, 'Where is my artisan order?');
    await userEvent.click(screen.getByRole('button', { name: /Send Message/i }));

    await waitFor(() =>
      expect(postSpy).toHaveBeenCalledWith('/contact', expect.objectContaining({
        name: 'Rohan Verma',
        email: 'rohan@example.org',
        subject: 'Order tracking query',
      }))
    );
    expect(await screen.findByText(/Message Received!/i)).toBeInTheDocument();
  });
});
