import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Recycle, ShieldCheck, ArrowRight, KeyRound, Eye, EyeOff } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { Spinner } from '../components/ui.jsx';
import LanguageSwitcher from '../components/LanguageSwitcher.jsx';

const HOME = { COLLECTOR: '/collector', RECYCLER: '/recycler', ADMIN: '/admin' };

/**
 * Demo helpers exist only in a local development build AND only when the
 * explicit flag is set. `import.meta.env.DEV` is false in every production
 * build, so this whole block and its values are removed by the bundler.
 */
const SHOW_DEMO = import.meta.env.DEV && import.meta.env.VITE_SHOW_DEMO_LOGINS === 'true';
const DEMO_LOGINS = SHOW_DEMO
  ? [
      { key: 'collector', phone: '9876543210', pin: '123456' },
      { key: 'recycler', phone: '9876500001', pin: '123456' },
      { key: 'admin', phone: '9000000000', pin: '432100' },
    ]
  : [];

export default function Login() {
  const { t } = useTranslation();
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [phone, setPhone] = useState('');
  const [pin, setPin] = useState('');
  const [showPin, setShowPin] = useState(false);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event) => {
    event.preventDefault();
    setError(null);
    if (!/^[6-9]\d{9}$/.test(phone.replace(/[\s-]/g, ''))) {
      setError(t('auth.phoneRule'));
      return;
    }
    // Four digits are accepted once for an older account, then the app asks
    // the user to choose a six-digit PIN. New PINs are always six digits.
    if (!/^\d{4,6}$/.test(pin)) {
      setError(t('auth.pinRule'));
      return;
    }
    setBusy(true);
    try {
      const user = await login(phone, pin);
      if (user.mustChangePin) {
        navigate('/change-pin', { replace: true });
        return;
      }
      const redirect = location.state?.from;
      navigate(redirect && redirect !== '/login' ? redirect : HOME[user.role] || '/', { replace: true });
    } catch (err) {
      setError(err.code === 'TOO_MANY_ATTEMPTS' ? t('auth.locked') : err.message || t('auth.loginFailed'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="auth">
      <aside className="auth-aside">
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
        <div>
          <h2>{t('auth.asideTitle')}</h2>
          <ul className="auth-points">
            <li>
              <ShieldCheck size={18} /> {t('auth.asidePoint1')}
            </li>
            <li>
              <ShieldCheck size={18} /> {t('auth.asidePoint2')}
            </li>
            <li>
              <ShieldCheck size={18} /> {t('auth.asidePoint3')}
            </li>
            <li>
              <KeyRound size={18} /> {t('auth.asidePoint4')}
            </li>
          </ul>
        </div>
        <p className="small" style={{ color: '#8FAA99', maxWidth: '34ch' }}>
          {t('about.limitText')}
        </p>
      </aside>

      <main className="auth-main">
        <div className="auth-card">
          <div className="row-between" style={{ marginBottom: 18 }}>
            <span className="eyebrow">{t('common.appName')}</span>
            <LanguageSwitcher compact />
          </div>

          <h1 style={{ fontSize: '2rem' }}>{t('auth.loginTitle')}</h1>
          <p className="muted" style={{ marginTop: 6 }}>
            {t('auth.loginSubtitle')}
          </p>

          <form className="form" onSubmit={submit} style={{ marginTop: 22 }} noValidate>
            {error ? (
              <div className="form-alert error" role="alert">
                {error}
              </div>
            ) : null}

            <div className="field">
              <label htmlFor="phone">{t('auth.phone')}</label>
              <input
                id="phone"
                className="input"
                inputMode="numeric"
                autoComplete="tel"
                placeholder={t('auth.phonePlaceholder')}
                value={phone}
                maxLength={10}
                onChange={(event) => setPhone(event.target.value.replace(/\D/g, ''))}
              />
            </div>

            <div className="field">
              <label htmlFor="pin">{t('auth.pin')}</label>
              <div style={{ position: 'relative' }}>
                <input
                  id="pin"
                  className="input pin-input"
                  type={showPin ? 'text' : 'password'}
                  inputMode="numeric"
                  autoComplete="current-password"
                  placeholder={t('auth.pinPlaceholder')}
                  value={pin}
                  maxLength={6}
                  onChange={(event) => setPin(event.target.value.replace(/\D/g, ''))}
                  style={{ letterSpacing: '0.4em', paddingRight: 44 }}
                />
                <button
                  type="button"
                  className="icon-btn"
                  onClick={() => setShowPin((v) => !v)}
                  aria-label={showPin ? t('auth.hidePin') : t('auth.showPin')}
                  style={{ position: 'absolute', right: 6, top: 6, width: 34, height: 34 }}
                >
                  {showPin ? <EyeOff size={16} /> : <Eye size={16} />}
                </button>
              </div>
              <span className="field-hint">{t('auth.pinHint')}</span>
            </div>

            <button type="submit" className="btn btn-primary btn-lg btn-block" disabled={busy}>
              {busy ? <Spinner light /> : <ArrowRight size={18} />}
              {busy ? t('auth.loggingIn') : t('auth.login')}
            </button>
          </form>

          <div className="row" style={{ marginTop: 18, justifyContent: 'space-between' }}>
            <Link to="/register/collector" className="small">
              {t('auth.noAccount')}
            </Link>
            <Link to="/register/recycler" className="small">
              {t('landing.ctaRecycler')}
            </Link>
          </div>

          <p className="tiny muted" style={{ marginTop: 14 }}>
            <Link to="/privacy">{t('privacy.link')}</Link>
          </p>

          {SHOW_DEMO ? (
            <div className="card flat tight" style={{ marginTop: 26, background: 'var(--surface-2)' }}>
              <div className="small strong" style={{ marginBottom: 6 }}>
                {t('common.demoData')} — {t('auth.demoLogins')}
              </div>
              <div className="small muted" style={{ lineHeight: 1.7 }}>
                {DEMO_LOGINS.map((entry, index) => (
                  <span key={entry.key}>
                    {index > 0 ? <br /> : null}
                    {t(`auth.${entry.key}`)} <span className="nums">{entry.phone}</span> / PIN{' '}
                    <span className="nums">{entry.pin}</span>
                  </span>
                ))}
              </div>
            </div>
          ) : null}
        </div>
      </main>
    </div>
  );
}
