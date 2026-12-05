import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import PageTransition from '../motion/PageTransition.jsx';
import { useTranslation } from 'react-i18next';
import { Recycle } from 'lucide-react';
import LanguageSwitcher from '../components/LanguageSwitcher.jsx';
import { useAuth } from '../context/AuthContext.jsx';

export const HOME_BY_ROLE = {
  COLLECTOR: '/collector',
  RECYCLER: '/recycler',
  ADMIN: '/admin',
};

export default function PublicLayout() {
  const { t } = useTranslation();
  const { user } = useAuth();

  return (
    <div className="public">
      <header className="public-nav">
        <Link to="/" className="brand">
          <span className="brand-mark">
            <Recycle size={19} />
          </span>
          <span>
            <span className="brand-name">CircularChain</span>
            <span className="brand-sub" style={{ display: 'block' }}>
              {t('common.tagline')}
            </span>
          </span>
        </Link>
        <nav className="public-links">
          <NavLink to="/how-it-works">{t('landing.howTitle')}</NavLink>
          <NavLink to="/about">{t('about.title')}</NavLink>
          {user ? (
            <Link className="btn btn-sm btn-primary" to={HOME_BY_ROLE[user.role] || '/'}>
              {t('nav.overview')}
            </Link>
          ) : (
            <>
              <Link className="btn btn-sm btn-ghost" to="/login">
                {t('landing.ctaLogin')}
              </Link>
              <Link className="btn btn-sm btn-primary" to="/register/collector">
                {t('landing.ctaCollector')}
              </Link>
            </>
          )}
          <LanguageSwitcher compact />
        </nav>
      </header>

      <div className="public-body">
        <PageTransition key={useLocation().pathname}>
          <Outlet />
        </PageTransition>
      </div>

      <footer className="public-foot">
        <div className="row-between">
          <span>CircularChain · {t('common.tagline')}</span>
          <span className="tiny">
            Prices shown are rule-based estimates. Simulated demo data is always labelled.
          </span>
        </div>
      </footer>
    </div>
  );
}
