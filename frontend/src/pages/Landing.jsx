import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ArrowRight,
  BatteryWarning,
  CloudOff,
  MapPin,
  ShieldCheck,
  TrendingUp,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';

const HOME = { COLLECTOR: '/collector', RECYCLER: '/recycler', ADMIN: '/admin' };

export default function Landing() {
  const { t } = useTranslation();
  const { user } = useAuth();

  return (
    <>
      <section className="hero">
        <div>
          <span className="eyebrow">{t('landing.eyebrow')}</span>
          <h1 style={{ marginTop: 12 }}>{t('landing.headline')}</h1>
          <p className="lede">{t('landing.lede')}</p>
          <div className="hero-actions">
            {user ? (
              <Link className="btn btn-primary btn-lg" to={HOME[user.role] || '/'}>
                {t('nav.overview')} <ArrowRight size={18} />
              </Link>
            ) : (
              <>
                <Link className="btn btn-primary btn-lg" to="/register/collector">
                  {t('landing.ctaCollector')} <ArrowRight size={18} />
                </Link>
                <Link className="btn btn-secondary btn-lg" to="/register/recycler">
                  {t('landing.ctaRecycler')}
                </Link>
              </>
            )}
          </div>
          <div className="row small muted" style={{ marginTop: 22, gap: 18 }}>
            <span className="row" style={{ gap: 6 }}>
              <ShieldCheck size={15} /> Verified recyclers only
            </span>
            <span className="row" style={{ gap: 6 }}>
              <TrendingUp size={15} /> Rule-based prices
            </span>
            <span className="row" style={{ gap: 6 }}>
              <CloudOff size={15} /> Offline lot capture
            </span>
          </div>
        </div>

        <div className="hero-panel">
          <div className="row-between" style={{ marginBottom: 14 }}>
            <span className="eyebrow" style={{ color: '#A7C1B0' }}>
              {t('landing.previewTitle')}
            </span>
            <span className="badge badge-terracotta">Illustrative</span>
          </div>

          <div className="hero-card">
            <div className="label">{t('landing.previewNet')}</div>
            <div className="value">₹2,848</div>
            <div className="small" style={{ color: '#9FBBA9', marginTop: 4 }}>
              12 kg PCB · 34 km · transport ₹265
            </div>
          </div>

          <div className="hero-card" style={{ marginTop: 12 }}>
            <div className="hero-rank">
              <span>Kovai Metal Recovery</span>
              <span className="badge badge-green">Score 80.7</span>
            </div>
            <div className="hero-rank">
              <span>GreenLoop E-Recyclers</span>
              <span className="badge badge-grey">Score 42.8</span>
            </div>
            <div className="hero-rank">
              <span>Reliability · quantity fit</span>
              <span className="muted small">0.25 · 0.20 weight</span>
            </div>
          </div>

          <p className="small" style={{ color: '#8FAA99', marginTop: 14 }}>
            Example values to show the comparison format. Real recommendations use your lot,
            authorised recyclers and live distances.
          </p>
        </div>
      </section>

      <section className="grid grid-2" style={{ marginBottom: 8 }}>
        {[
          { icon: <TrendingUp size={20} />, title: 'landing.feature1Title', text: 'landing.feature1Text' },
          { icon: <MapPin size={20} />, title: 'landing.feature2Title', text: 'landing.feature2Text' },
          { icon: <ShieldCheck size={20} />, title: 'landing.feature3Title', text: 'landing.feature3Text' },
          { icon: <BatteryWarning size={20} />, title: 'landing.feature4Title', text: 'landing.feature4Text' },
        ].map((feature) => (
          <article className="feature" key={feature.title}>
            <div className="tile-icon">{feature.icon}</div>
            <h3>{t(feature.title)}</h3>
            <p className="muted small" style={{ marginTop: 6 }}>
              {t(feature.text)}
            </p>
          </article>
        ))}
      </section>

      <section className="band">
        <h2>{t('landing.bandTitle')}</h2>
        <p style={{ marginTop: 10, maxWidth: '62ch' }}>{t('landing.bandText')}</p>
      </section>

      <section>
        <span className="eyebrow">{t('landing.howTitle')}</span>
        <div className="grid grid-4" style={{ marginTop: 14 }}>
          {['landing.step1', 'landing.step2', 'landing.step3', 'landing.step4'].map((step, index) => (
            <div className="card" key={step}>
              <div className="row" style={{ gap: 10, alignItems: 'flex-start' }}>
                <span className="step-number">{index + 1}</span>
                <p style={{ fontSize: '0.9rem' }}>{t(step)}</p>
              </div>
            </div>
          ))}
        </div>
      </section>
    </>
  );
}
