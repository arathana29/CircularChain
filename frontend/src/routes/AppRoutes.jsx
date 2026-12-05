import { useEffect } from 'react';
import { Route, Routes, useLocation } from 'react-router-dom';
import PublicLayout from '../layouts/PublicLayout.jsx';
import AppLayout from '../layouts/AppLayout.jsx';
import ProtectedRoute from './ProtectedRoute.jsx';

import Landing from '../pages/Landing.jsx';
import About from '../pages/About.jsx';
import HowItWorks from '../pages/HowItWorks.jsx';
import Login from '../pages/Login.jsx';
import RegisterCollector from '../pages/RegisterCollector.jsx';
import RegisterRecycler from '../pages/RegisterRecycler.jsx';
import NotFound from '../pages/NotFound.jsx';

import CollectorDashboard from '../pages/collector/Dashboard.jsx';
import NewLot from '../pages/collector/NewLot.jsx';
import PriceCheck from '../pages/collector/PriceCheck.jsx';
import Matches from '../pages/collector/Matches.jsx';
import MyLots from '../pages/collector/MyLots.jsx';
import LotDetails from '../pages/collector/LotDetails.jsx';
import Earnings from '../pages/collector/Earnings.jsx';
import Safety from '../pages/collector/Safety.jsx';

import RecyclerDashboard from '../pages/recycler/Dashboard.jsx';
import IncomingLots from '../pages/recycler/IncomingLots.jsx';
import ConfirmHandover from '../pages/recycler/ConfirmHandover.jsx';
import RecyclerPrices from '../pages/recycler/Prices.jsx';

import AdminDashboard from '../pages/admin/Dashboard.jsx';
import AdminRecyclers from '../pages/admin/Recyclers.jsx';
import AdminMaterials from '../pages/admin/Materials.jsx';
import AdminPrices from '../pages/admin/Prices.jsx';
import AdminUsers from '../pages/admin/Users.jsx';
import AdminTransactions from '../pages/admin/Transactions.jsx';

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
    </>
  );
}
