import { useEffect } from 'react';
import { Route, Routes, useLocation } from 'react-router-dom';
import { lazy, Suspense } from 'react';
import PublicLayout from '../layouts/PublicLayout.jsx';
import AppLayout from '../layouts/AppLayout.jsx';
import ProtectedRoute from './ProtectedRoute.jsx';

const Landing = lazy(() => import('../pages/Landing.jsx'));
const About = lazy(() => import('../pages/About.jsx'));
const HowItWorks = lazy(() => import('../pages/HowItWorks.jsx'));
const Login = lazy(() => import('../pages/Login.jsx'));
const RegisterCollector = lazy(() => import('../pages/RegisterCollector.jsx'));
const RegisterRecycler = lazy(() => import('../pages/RegisterRecycler.jsx'));
const NotFound = lazy(() => import('../pages/NotFound.jsx'));

const CollectorDashboard = lazy(() => import('../pages/collector/Dashboard.jsx'));
const NewLot = lazy(() => import('../pages/collector/NewLot.jsx'));
const PriceCheck = lazy(() => import('../pages/collector/PriceCheck.jsx'));
const Matches = lazy(() => import('../pages/collector/Matches.jsx'));
const MyLots = lazy(() => import('../pages/collector/MyLots.jsx'));
const LotDetails = lazy(() => import('../pages/collector/LotDetails.jsx'));
const Earnings = lazy(() => import('../pages/collector/Earnings.jsx'));
const Safety = lazy(() => import('../pages/collector/Safety.jsx'));

const RecyclerDashboard = lazy(() => import('../pages/recycler/Dashboard.jsx'));
const IncomingLots = lazy(() => import('../pages/recycler/IncomingLots.jsx'));
const ConfirmHandover = lazy(() => import('../pages/recycler/ConfirmHandover.jsx'));
const RecyclerPrices = lazy(() => import('../pages/recycler/Prices.jsx'));

const AdminDashboard = lazy(() => import('../pages/admin/Dashboard.jsx'));
const AdminRecyclers = lazy(() => import('../pages/admin/Recyclers.jsx'));
const AdminMaterials = lazy(() => import('../pages/admin/Materials.jsx'));
const AdminPrices = lazy(() => import('../pages/admin/Prices.jsx'));
const AdminUsers = lazy(() => import('../pages/admin/Users.jsx'));
const AdminTransactions = lazy(() => import('../pages/admin/Transactions.jsx'));

function ScrollToTop() {
  const { pathname } = useLocation();
  useEffect(() => {
    window.scrollTo({ top: 0, behavior: 'instant' in window ? 'instant' : 'auto' });
  }, [pathname]);
  return null;
}

export default function AppRoutes() {
  return (
    <>
      <ScrollToTop />
      <Suspense fallback={<div className="page-loading">Loading…</div>}>
      <Routes>
        <Route element={<PublicLayout />}>
          <Route path="/" element={<Landing />} />
          <Route path="/about" element={<About />} />
          <Route path="/how-it-works" element={<HowItWorks />} />
        </Route>

        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<RegisterCollector />} />
        <Route path="/register/collector" element={<RegisterCollector />} />
        <Route path="/register/recycler" element={<RegisterRecycler />} />

        <Route
          path="/collector"
          element={
            <ProtectedRoute role="COLLECTOR">
              <AppLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<CollectorDashboard />} />
          <Route path="new-lot" element={<NewLot />} />
          <Route path="prices" element={<PriceCheck />} />
          <Route path="matches" element={<Matches />} />
          <Route path="matches/:lotId" element={<Matches />} />
          <Route path="lots" element={<MyLots />} />
          <Route path="lots/:id" element={<LotDetails />} />
          <Route path="earnings" element={<Earnings />} />
          <Route path="safety" element={<Safety />} />
        </Route>

        <Route
          path="/recycler"
          element={
            <ProtectedRoute role="RECYCLER">
              <AppLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<RecyclerDashboard />} />
          <Route path="lots" element={<IncomingLots />} />
          <Route path="lots/:id/confirm" element={<ConfirmHandover />} />
          <Route path="prices" element={<RecyclerPrices />} />
        </Route>

        <Route
          path="/admin"
          element={
            <ProtectedRoute role="ADMIN">
              <AppLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<AdminDashboard />} />
          <Route path="recyclers" element={<AdminRecyclers />} />
          <Route path="materials" element={<AdminMaterials />} />
          <Route path="prices" element={<AdminPrices />} />
          <Route path="users" element={<AdminUsers />} />
          <Route path="transactions" element={<AdminTransactions />} />
        </Route>

        <Route path="*" element={<NotFound />} />
      </Routes>
      </Suspense>
    </>
  );
}
