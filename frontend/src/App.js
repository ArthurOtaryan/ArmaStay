// src/App.js
import React, { Suspense, lazy, useEffect } from 'react';
import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom';
import { Elements } from '@stripe/react-stripe-js';
import { loadStripe } from '@stripe/stripe-js';
import './App.css';
import './styles/theme.css';
import Navbar from './component/common/Navbar';
import FooterComponent from './component/common/Footer';
import LoginPage from './component/auth/LoginPage';
import RegisterPage from './component/auth/RegisterPage';
import HomePage from './component/home/HomePage';
import AllRoomsPage from './component/booking_rooms/AllRoomsPage';
import RoomDetailsBookingPage from './component/booking_rooms/RoomDetailsPage';
import FindBookingPage from './component/booking_rooms/FindBookingPage';
import AiChatWidget from './component/chat/AiChatWidget';
import FavoriteNotice from './component/favorites/FavoriteNotice';
import CompareBar from './component/compare/CompareBar';
import { ProtectedRoute, AdminRoute, LandlordRoute, ChatRoute, MessagesRoute, PaymentRoute } from './service/guard';
import { UiLocaleProvider, useUiLocale } from './context/UiLocaleContext';
import RouteErrorBoundary from './component/common/ErrorBoundary';
import { COPY } from './constants/uiCopy';
import { FxRatesProvider } from './context/FxRatesContext';

// Pages outside the main guest path load on first visit, so the home page ships a smaller bundle.
const ComparePage = lazy(() => import('./component/compare/ComparePage'));
const ForgotPasswordPage = lazy(() => import('./component/auth/ForgotPasswordPage'));
const ArmeniaMapPage = lazy(() => import('./component/map/ArmeniaMapPage'));
const RoutePlannerPage = lazy(() => import('./component/routes/RoutePlannerPage'));
const MyRoutesPage = lazy(() => import('./component/routes/MyRoutesPage'));
const AdminPage = lazy(() => import('./component/admin/AdminPage'));
const ManageHotelsPage = lazy(() => import('./component/admin/ManageHotelsPage'));
const ManageRoomPage = lazy(() => import('./component/admin/ManageRoomPage'));
const EditRoomPage = lazy(() => import('./component/admin/EditRoomPage'));
const AddRoomPage = lazy(() => import('./component/admin/AddRoomPage'));
const ManageBookingsPage = lazy(() => import('./component/admin/ManageBookingsPage'));
const EditBookingPage = lazy(() => import('./component/admin/EditBookingPage'));
const AdminModerationPage = lazy(() => import('./component/admin/AdminModerationPage'));
const ManageEventsPage = lazy(() => import('./component/admin/ManageEventsPage'));
const AdminModerationDetailPage = lazy(() => import('./component/admin/AdminModerationDetailPage'));
const LandlordListingsPage = lazy(() => import('./component/landlord/LandlordListingsPage'));
const LandlordListingFormPage = lazy(() => import('./component/landlord/LandlordListingFormPage'));
const LandlordCalendarPage = lazy(() => import('./component/landlord/LandlordCalendarPage'));
const LandlordPriceSuggestionsPage = lazy(() => import('./component/landlord/LandlordPriceSuggestionsPage'));
const LandlordReviewsPage = lazy(() => import('./component/landlord/LandlordReviewsPage'));
const LandlordHonestyPage = lazy(() => import('./component/landlord/LandlordHonestyPage'));
const AdminReviewTrustPage = lazy(() => import('./component/admin/AdminReviewTrustPage'));
const AdminHonestyPage = lazy(() => import('./component/admin/AdminHonestyPage'));
const ProfilePage = lazy(() => import('./component/profile/ProfilePage'));
const EditProfilePage = lazy(() => import('./component/profile/EditProfilePage'));
const ChatPage = lazy(() => import('./component/chat/ChatPage'));
const MessagesPage = lazy(() => import('./component/messages/MessagesPage'));
const PaymentPage = lazy(() => import('./component/payment/PaymentPage'));

// Initialize Stripe from frontend/.env (REACT_APP_STRIPE_PUBLIC_KEY)
const stripePromise = loadStripe(process.env.REACT_APP_STRIPE_PUBLIC_KEY);

function ScrollToTop() {
  const { pathname } = useLocation();

  useEffect(() => {
    window.scrollTo(0, 0);
  }, [pathname]);

  return null;
}

function PageLoading() {
  const { t } = useUiLocale();
  return <p className="page-loading">{t(COPY.common.loading)}</p>;
}

function App() {
  return (
    <UiLocaleProvider>
    <FxRatesProvider>
    <BrowserRouter>
      <ScrollToTop />
      <Elements stripe={stripePromise}>
        <div className="App">
          <Navbar />
          <FavoriteNotice />
          <CompareBar />
          <AiChatWidget />
          <div className="content">
            <RouteErrorBoundary>
            <Suspense fallback={<PageLoading />}>
            <Routes>
              {/* Public Routes */}
              <Route exact path="/" element={<Navigate to="/home" replace />} />
              <Route exact path="/home" element={<HomePage />} />
              <Route exact path="/login" element={<LoginPage />} />
              <Route path="/register" element={<RegisterPage />} />
              <Route path="/forgot-password" element={<ForgotPasswordPage />} />
              <Route path="/rooms" element={<AllRoomsPage />} />
              <Route path="/map" element={<ArmeniaMapPage />} />
              <Route path="/route" element={<RoutePlannerPage />} />
              <Route path="/my-routes" element={<ProtectedRoute element={<MyRoutesPage />} />} />
              <Route path="/find-booking" element={<FindBookingPage />} />
              <Route path="/compare" element={<ComparePage />} />

              <Route path="/room-details-book/:roomId" element={<RoomDetailsBookingPage />} />

              {/* Protected Routes */}
              <Route path="/profile"
                element={<ProtectedRoute element={<ProfilePage />} />}
              />
              <Route path="/edit-profile"
                element={<ProtectedRoute element={<EditProfilePage />} />}
              />
              <Route path="/chat"
                element={<ChatRoute element={<ChatPage />} />}
              />
              <Route path="/messages"
                element={<MessagesRoute element={<MessagesPage />} />}
              />

              {/* Admin Routes */}
              <Route path="/admin"
                element={<AdminRoute element={<AdminPage />} />}
              />
              <Route path="/admin/events"
                element={<AdminRoute element={<ManageEventsPage />} />}
              />
              <Route path="/admin/manage-hotels"
                element={<AdminRoute element={<ManageHotelsPage />} />}
              />
              <Route path="/admin/manage-rooms"
                element={<AdminRoute element={<ManageRoomPage />} />}
              />
              <Route path="/admin/rooms/:roomId/calendar"
                element={<AdminRoute element={<LandlordCalendarPage />} />}
              />
              <Route path="/admin/edit-room/:roomId"
                element={<AdminRoute element={<EditRoomPage />} />}
              />
              <Route path="/admin/add-room"
                element={<AdminRoute element={<AddRoomPage />} />}
              />
              <Route path="/admin/manage-bookings"
                element={<AdminRoute element={<ManageBookingsPage />} />}
              />
              <Route path="/admin/edit-booking/:bookingCode"
                element={<AdminRoute element={<EditBookingPage />} />}
              />
              <Route path="/admin/moderation"
                element={<AdminRoute element={<AdminModerationPage />} />}
              />
              <Route path="/admin/review-trust"
                element={<AdminRoute element={<AdminReviewTrustPage />} />}
              />
              <Route path="/admin/honesty"
                element={<AdminRoute element={<AdminHonestyPage />} />}
              />
              <Route path="/admin/moderation/:roomId"
                element={<AdminRoute element={<AdminModerationDetailPage />} />}
              />

              {/* Landlord Routes */}
              <Route path="/landlord/reviews"
                element={<LandlordRoute element={<LandlordReviewsPage />} />}
              />
              <Route path="/landlord"
                element={<LandlordRoute element={<LandlordListingsPage />} />}
              />
              <Route path="/landlord/listings/new"
                element={<LandlordRoute element={<LandlordListingFormPage />} />}
              />
              <Route path="/landlord/listings/:roomId/prices"
                element={<LandlordRoute element={<LandlordPriceSuggestionsPage />} />}
              />
              <Route path="/landlord/listings/:roomId/honesty"
                element={<LandlordRoute element={<LandlordHonestyPage />} />}
              />
              <Route path="/landlord/listings/:roomId/calendar"
                element={<LandlordRoute element={<LandlordCalendarPage />} />}
              />
              <Route path="/landlord/listings/:roomId"
                element={<LandlordRoute element={<LandlordListingFormPage />} />}
              />

              {/* Payment Route */}
              <Route path="/payment" element={<PaymentRoute element={<PaymentPage />} />} />

              {/* Fallback Route */}
              <Route path="*" element={<Navigate to="/home" replace />} />
            </Routes>
            </Suspense>
            </RouteErrorBoundary>
          </div>
          <FooterComponent />
        </div>
      </Elements>
    </BrowserRouter>
    </FxRatesProvider>
    </UiLocaleProvider>
  );
}

export default App;
