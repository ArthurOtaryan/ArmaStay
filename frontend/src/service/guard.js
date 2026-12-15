
// src/ProtectedRoute.js
import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import ApiService from './ApiService';


export const ProtectedRoute = ({ element: Component }) => {
  const location = useLocation();

  return ApiService.isAuthenticated() ? (
    Component
  ) : (
    <Navigate to="/login" replace state={{ from: location }} />
  );
};


export const AdminRoute = ({ element: Component }) => {
  const location = useLocation();

  return ApiService.isAdmin() ? (
    Component
  ) : (
    <Navigate to="/login" replace state={{ from: location }} />
  );
};


export const LandlordRoute = ({ element: Component }) => {
  const location = useLocation();

  return ApiService.isLandlord() ? (
    Component
  ) : (
    <Navigate to="/login" replace state={{ from: location }} />
  );
};


export const MessagesRoute = ({ element: Component }) => {
  const location = useLocation();

  if (!ApiService.isAuthenticated()) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }
  if (!ApiService.isUser() && !ApiService.isLandlord()) {
    return <Navigate to="/home" replace />;
  }
  return Component;
};


export const ChatRoute = ({ element: Component }) => {
  const location = useLocation();

  if (!ApiService.isAuthenticated()) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }
  if (ApiService.isLandlord()) {
    return <Navigate to="/landlord" replace />;
  }
  return Component;
};


export const PaymentRoute = ({ element: Component }) => {
  const location = useLocation();

  if (!ApiService.isAuthenticated()) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }
  if (ApiService.isLandlord()) {
    return <Navigate to="/landlord" replace />;
  }
  return Component;
};
