import { useEffect } from 'react';
import { Route, Routes, useLocation } from 'react-router-dom';
import { lazy, Suspense } from 'react';
import { useTranslation } from 'react-i18next';
import PublicLayout from '../layouts/PublicLayout.jsx';
import AppLayout from '../layouts/AppLayout.jsx';
import ProtectedRoute from './ProtectedRoute.jsx';

const Landing = lazy(() => import('../pages/Landing.jsx'));
const About = lazy(() => import('../pages/About.jsx'));
const HowItWorks = lazy(() => import('../pages/HowItWorks.jsx'));
const Login = lazy(() => import('../pages/Login.jsx'));
const ChangePin = lazy(() => import('../pages/ChangePin.jsx'));
const Privacy = lazy(() => import('../pages/Privacy.jsx'));
const RegisterCollector = lazy(() => import('../pages/RegisterCollector.jsx'));
const RegisterRecycler = lazy(() => import('../pages/RegisterRecycler.jsx'));
const NotFound = lazy(() => import('../pages/NotFound.jsx'));

const CollectorDashboard = lazy(() => import('../pages/collector/Dashboard.jsx'));
const NewLot = lazy(() => import('../pages/collector/NewLot.jsx'));
const PriceCheck = lazy(() => import('../pages/collector/PriceCheck.jsx'));
const Matches = lazy(() => import('../pages/collector/Matches.jsx'));
const MyLots = lazy(() => import('../pages/collector/MyLots.jsx'));
const LotDetails = lazy(() => import('../pages/collector/LotDetails.jsx'));
const EditLot = lazy(() => import('../pages/collector/EditLot.jsx'));
const Earnings = lazy(() => import('../pages/collector/Earnings.jsx'));
const Safety = lazy(() => import('../pages/collector/Safety.jsx'));

const RecyclerDashboard = lazy(() => import('../pages/recycler/Dashboard.jsx'));
const IncomingLots = lazy(() => import('../pages/recycler/IncomingLots.jsx'));
const ConfirmHandover = lazy(() => import('../pages/recycler/ConfirmHandover.jsx'));
const RecyclerPrices = lazy(() => import('../pages/recycler/Prices.jsx'));
const RecyclerHistory = lazy(() => import('../pages/recycler/History.jsx'));

const AdminDashboard = lazy(() => import('../pages/admin/Dashboard.jsx'));
const AdminRecyclers = lazy(() => import('../pages/admin/Recyclers.jsx'));
const AdminMaterials = lazy(() => import('../pages/admin/Materials.jsx'));
const AdminPrices = lazy(() => import('../pages/admin/Prices.jsx'));
const AdminUsers = lazy(() => import('../pages/admin/Users.jsx'));
const AdminTransactions = lazy(() => import('../pages/admin/Transactions.jsx'));
const AdminAudit = lazy(() => import('../pages/admin/Audit.jsx'));
const AdminLedgerAdjustment = lazy(() => import('../pages/admin/LedgerAdjustment.jsx'));

function ScrollToTop() {
  const { pathname } = useLocation();
  useEffect(() => {
    window.scrollTo({ top: 0, behavior: 'instant' in window ? 'instant' : 'auto' });
  }, [pathname]);
  return null;
}

export default function AppRoutes() {
  const { t } = useTranslation();
  return (
    <>
      <ScrollToTop />
      <Suspense fallback={<div className="page-loading">{t('common.loading')}</div>}>
      <Routes>
        <Route element={<PublicLayout />}>
          <Route path="/" element={<Landing />} />
          <Route path="/about" element={<About />} />
          <Route path="/how-it-works" element={<HowItWorks />} />
          <Route path="/privacy" element={<Privacy />} />
        </Route>

        <Route path="/login" element={<Login />} />
        <Route path="/change-pin" element={<ChangePin />} />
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
          <Route path="lots/:id/edit" element={<EditLot />} />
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
          <Route path="transactions" element={<RecyclerHistory />} />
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
          <Route path="ledger" element={<AdminLedgerAdjustment />} />
          <Route path="audit" element={<AdminAudit />} />
        </Route>

        <Route path="*" element={<NotFound />} />
      </Routes>
      </Suspense>
    </>
  );
}
