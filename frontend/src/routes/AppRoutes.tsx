import React from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import { MainLayout } from '../components/layouts/MainLayout';
import { Home } from '../components/pages/public/Home';
import { About } from '../components/pages/public/About';
import { Shop } from '../components/pages/public/Shop';
import { ProductDetails } from '../components/pages/public/ProductDetails';
import { ImpactHub } from '../components/pages/public/ImpactHub';
import { Campaigns } from '../components/pages/public/Campaigns';
import { CampaignDetails } from '../components/pages/public/CampaignDetails';
import { ImpactStories } from '../components/pages/public/ImpactStories';
import { StoryDetails } from '../components/pages/public/StoryDetails';
import { Contact } from '../components/pages/public/Contact';
import { Policies } from '../components/pages/public/Policies';
import { NotFound } from '../components/pages/public/NotFound';

import { Login } from '../components/pages/customer/Login';
import { Register } from '../components/pages/customer/Register';
import { Profile } from '../components/pages/customer/Profile';
import { Wishlist } from '../components/pages/customer/Wishlist';
import { Checkout } from '../components/pages/customer/Checkout';

import { ProtectedRoute } from './ProtectedRoute';

export const AppRoutes: React.FC = () => {
  return (
    <Routes>
      <Route element={<MainLayout />}>
        <Route path="/" element={<Home />} />
        <Route path="/about" element={<About />} />
        <Route path="/shop" element={<Shop />} />
        <Route path="/product/:slug" element={<ProductDetails />} />
        <Route path="/impact" element={<ImpactHub />} />
        <Route path="/campaigns" element={<Campaigns />} />
        <Route path="/campaigns/:slug" element={<CampaignDetails />} />
        <Route path="/stories" element={<ImpactStories />} />
        <Route path="/stories/:slug" element={<StoryDetails />} />
        <Route path="/contact" element={<Contact />} />
        <Route path="/policies/:type" element={<Policies />} />

        {/* Guest Auth */}
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />

        {/* Authenticated Customer Routes */}
        <Route path="/profile" element={<ProtectedRoute><Profile /></ProtectedRoute>} />
        <Route path="/wishlist" element={<ProtectedRoute><Wishlist /></ProtectedRoute>} />
        <Route path="/checkout" element={<ProtectedRoute><Checkout /></ProtectedRoute>} />

        <Route path="*" element={<NotFound />} />
      </Route>
      <Route path="/admin/*" element={<Navigate to="/" replace />} />
    </Routes>
  );
};
