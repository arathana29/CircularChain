import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  BadgeIndianRupee,
  BatteryWarning,
  CircleDollarSign,
  LayoutDashboard,
  LogOut,
  Menu,
  Package,
  PlusCircle,
  Recycle,
  Search,
  ShieldCheck,
  Store,
  ToggleRight,
  TrendingUp,
  Truck,
  Users,
  Wallet,
  Warehouse,
  X,
  CloudOff,
  RefreshCw,
  History,
  Scale,
  ScrollText,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import PageTransition from '../motion/PageTransition.jsx';
import { useSync } from '../hooks/useSync.js';
import LanguageSwitcher from '../components/LanguageSwitcher.jsx';
import { initials } from '../utils/format.js';

const NAV = {
  COLLECTOR: [
    { to: '/collector', label: 'nav.overview', icon: LayoutDashboard, end: true },
    { to: '/collector/new-lot', label: 'nav.newLot', icon: PlusCircle },
    { to: '/collector/prices', label: 'nav.priceCheck', icon: TrendingUp },
    { to: '/collector/matches', label: 'nav.matches', icon: Search },
    { to: '/collector/lots', label: 'nav.myLots', icon: Package },
    { to: '/collector/earnings', label: 'nav.earnings', icon: Wallet },
    { to: '/collector/safety', label: 'nav.safety', icon: BatteryWarning },
  ],
  RECYCLER: [
    { to: '/recycler', label: 'nav.overview', icon: LayoutDashboard, end: true },
    { to: '/recycler/lots', label: 'nav.incoming', icon: Truck },
    { to: '/recycler/transactions', label: 'nav.history', icon: History },
    { to: '/recycler/prices', label: 'nav.prices', icon: CircleDollarSign },
  ],
  ADMIN: [
    { to: '/admin', label: 'nav.adminHome', icon: LayoutDashboard, end: true },
    { to: '/admin/recyclers', label: 'nav.recyclers', icon: ShieldCheck },
    { to: '/admin/materials', label: 'nav.materials', icon: Recycle },
    { to: '/admin/prices', label: 'nav.prices', icon: BadgeIndianRupee },
    { to: '/admin/users', label: 'nav.users', icon: Users },
    { to: '/admin/transactions', label: 'nav.transactions', icon: Store },
    { to: '/admin/ledger', label: 'nav.adjustment', icon: Scale },
    { to: '/admin/audit', label: 'nav.audit', icon: ScrollText },
  ],
};

const MOBILE_COLLECTOR = [
  { to: '/collector', label: 'nav.overview', icon: LayoutDashboard, end: true },
  { to: '/collector/new-lot', label: 'nav.newLot', icon: PlusCircle },
  { to: '/collector/prices', label: 'nav.priceCheck', icon: TrendingUp },
  { to: '/collector/lots', label: 'nav.myLots', icon: Package },
  { to: '/collector/earnings', label: 'nav.earnings', icon: Wallet },
];

const MOBILE_RECYCLER = [
  { to: '/recycler', label: 'nav.overview', icon: LayoutDashboard, end: true },
  { to: '/recycler/lots', label: 'nav.incoming', icon: Truck },
  { to: '/recycler/transactions', label: 'nav.history', icon: History },
  { to: '/recycler/prices', label: 'nav.prices', icon: CircleDollarSign },
];

const MOBILE_ADMIN = [
  { to: '/admin', label: 'nav.adminHome', icon: LayoutDashboard, end: true },
  { to: '/admin/recyclers', label: 'nav.recyclers', icon: ShieldCheck },
  { to: '/admin/transactions', label: 'nav.transactions', icon: Store },
  { to: '/admin/ledger', label: 'nav.adjustment', icon: Scale },
  { to: '/admin/audit', label: 'nav.audit', icon: ScrollText },
];

const TITLES = {
  '/collector': 'nav.overview',
  '/collector/new-lot': 'nav.newLot',
  '/collector/prices': 'nav.priceCheck',
  '/collector/matches': 'nav.matches',
  '/collector/lots': 'nav.myLots',
  '/collector/earnings': 'nav.earnings',
  '/collector/safety': 'nav.safety',
  '/recycler': 'nav.overview',
  '/recycler/lots': 'nav.incoming',
  '/recycler/transactions': 'nav.history',
  '/recycler/prices': 'nav.prices',
  '/admin': 'nav.adminHome',
  '/admin/recyclers': 'nav.recyclers',
  '/admin/materials': 'nav.materials',
  '/admin/prices': 'nav.prices',
  '/admin/users': 'nav.users',
  '/admin/transactions': 'nav.transactions',
  '/admin/ledger': 'nav.adjustment',
  '/admin/audit': 'nav.audit',
};

export default function AppLayout() {
  const { user, logout } = useAuth();
  const { t } = useTranslation();
  const location = useLocation();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);
  const { online, pending, syncing, runSync } = useSync();

  useEffect(() => {
    document.body.classList.remove('collector', 'recycler', 'admin');
    if (user?.role === 'COLLECTOR') document.body.classList.add('collector');
    if (user?.role === 'RECYCLER') document.body.classList.add('recycler');
    if (user?.role === 'ADMIN') document.body.classList.add('admin');
    return () => document.body.classList.remove('collector', 'recycler', 'admin');
  }, [user?.role]);

  useEffect(() => {
    setMenuOpen(false);
  }, [location.pathname]);

  const items = NAV[user?.role] || [];
  const titleKey = Object.entries(TITLES).find(
    ([path]) => location.pathname === path || location.pathname.startsWith(`${path}/`)
  )?.[1];

  const handleLogout = () => {
    logout();
    navigate('/login', { replace: true });
  };

  return (
    <div className="shell">
      <aside className={`sidebar ${menuOpen ? 'open' : ''}`}>
        <NavLink to="/" className="brand">
          <span className="brand-mark">
            <Recycle size={19} />
          </span>
          <span>
            <span className="brand-name">CircularChain</span>
            <span className="brand-sub" style={{ display: 'block' }}>
              {t('common.tagline')}
            </span>
          </span>
        </NavLink>

        <nav className="nav-group" aria-label="Main">
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
              onClick={() => setMenuOpen(false)}
            >
              <item.icon size={18} />
              {t(item.label)}
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-foot">
          {pending > 0 ? (
            <button
              type="button"
              className="btn btn-secondary btn-block btn-sm"
              style={{ marginBottom: 10 }}
              onClick={() => runSync().catch(() => {})}
              disabled={syncing || !online}
            >
              <RefreshCw size={14} /> {pending} {t('common.pendingSync')}
            </button>
          ) : null}
          <div className="user-chip">
            <span className="avatar">{initials(user?.name)}</span>
            <span className="user-meta">
              <span className="user-name">{user?.name}</span>
              <span className="user-role">{t(`auth.${user?.role === 'ADMIN' ? 'collector' : user?.role?.toLowerCase()}`)}</span>
            </span>
            <button type="button" className="icon-btn" onClick={handleLogout} aria-label={t('common.signOut')} title={t('common.signOut')}>
              <LogOut size={16} />
            </button>
          </div>
        </div>
      </aside>

      {menuOpen ? (
        <button
          type="button"
          aria-label={t('common.close')}
          onClick={() => setMenuOpen(false)}
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(20,38,27,0.35)',
            border: 0,
            zIndex: 25,
          }}
        />
      ) : null}

      <div className="main">
        <header className="topbar">
          <button type="button" className="icon-btn sidebar-toggle" onClick={() => setMenuOpen(true)} aria-label="Menu">
            {menuOpen ? <X size={18} /> : <Menu size={18} />}
          </button>
          <h1>{titleKey ? t(titleKey) : t('common.appName')}</h1>
          <div className="topbar-actions">
            {!online ? (
              <span className="badge badge-amber">
                <CloudOff size={13} /> {t('common.offline')}
              </span>
            ) : pending > 0 ? (
              <span className="badge badge-blue">{pending} {t('common.pendingSync')}</span>
            ) : null}
            <LanguageSwitcher compact />
          </div>
        </header>

        {!online ? (
          <div className="offline-bar">
            <CloudOff size={15} />
            <span>
              {t('common.offline')} — {t('common.offlineHelp')}
            </span>
          </div>
        ) : null}

        <main className="content">
          <PageTransition key={location.pathname}>
            <Outlet />
          </PageTransition>
        </main>

        {user?.role === 'COLLECTOR' || user?.role === 'RECYCLER' || user?.role === 'ADMIN' ? (
          <nav className="mobile-nav" aria-label="Quick navigation">
            {(user?.role === 'COLLECTOR'
              ? MOBILE_COLLECTOR
              : user?.role === 'RECYCLER'
              ? MOBILE_RECYCLER
              : MOBILE_ADMIN
            ).map((item) => (
              <NavLink key={item.to} to={item.to} end={item.end} className={({ isActive }) => (isActive ? 'active' : '')}>
                <item.icon size={19} />
                {t(item.label)}
              </NavLink>
            ))}
          </nav>
        ) : null}
      </div>
    </div>
  );
}
