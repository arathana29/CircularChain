import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { KeyRound, ShieldCheck } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { Card, Field, Spinner } from '../components/ui.jsx';
import LanguageSwitcher from '../components/LanguageSwitcher.jsx';

const HOME = { COLLECTOR: '/collector', RECYCLER: '/recycler', ADMIN: '/admin' };

export default function ChangePin() {
  const { t } = useTranslation();
  const { user, changePin, logout } = useAuth();
  const navigate = useNavigate();
  const [currentPin, setCurrentPin] = useState('');
  const [newPin, setNewPin] = useState('');
  const [confirmPin, setConfirmPin] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event) => {
    event.preventDefault();
    setError(null);
    if (!/^\d{4,6}$/.test(currentPin)) return setError(t('auth.pinRule'));
    if (!/^\d{6}$/.test(newPin)) return setError(t('changePin.sixDigits'));
    if (newPin !== confirmPin) return setError(t('changePin.mismatch'));
    if (newPin === currentPin) return setError(t('changePin.samePin'));

    setBusy(true);
    try {
      await changePin(currentPin, newPin);
      navigate(HOME[user?.role] || '/', { replace: true });
    } catch (err) {
      setError(err.message || t('auth.loginFailed'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="auth" style={{ gridTemplateColumns: '1fr' }}>
      <main className="auth-main" style={{ paddingTop: 28 }}>
        <div className="auth-card" style={{ width: 'min(460px, 100%)' }}>
          <div className="row-between" style={{ marginBottom: 18 }}>
            <span className="eyebrow">
              <ShieldCheck size={15} /> {t('changePin.title')}
            </span>
            <LanguageSwitcher compact />
          </div>

          <h1 style={{ fontSize: '1.6rem' }}>{t('changePin.heading')}</h1>
          <p className="muted small" style={{ marginTop: 6 }}>
            {user?.mustChangePin ? t('changePin.required') : t('changePin.subtitle')}
          </p>

          <Card flat className="tight" style={{ marginTop: 18 }}>
            <form className="form" onSubmit={submit} noValidate>
              {error ? (
                <div className="form-alert error" role="alert">
                  {error}
                </div>
              ) : null}

              <Field label={t('changePin.current')}>
                <input
                  className="input pin-input"
                  type="password"
                  inputMode="numeric"
                  autoComplete="current-password"
                  maxLength={6}
                  value={currentPin}
                  onChange={(event) => setCurrentPin(event.target.value.replace(/\D/g, ''))}
                  style={{ letterSpacing: '0.4em' }}
                  required
                />
              </Field>

              <Field label={t('changePin.new')} hint={t('changePin.newHint')}>
                <input
                  className="input pin-input"
                  type="password"
                  inputMode="numeric"
                  autoComplete="new-password"
                  maxLength={6}
                  value={newPin}
                  onChange={(event) => setNewPin(event.target.value.replace(/\D/g, ''))}
                  style={{ letterSpacing: '0.4em' }}
                  required
                />
              </Field>

              <Field label={t('changePin.confirm')}>
                <input
                  className="input pin-input"
                  type="password"
                  inputMode="numeric"
                  autoComplete="new-password"
                  maxLength={6}
                  value={confirmPin}
                  onChange={(event) => setConfirmPin(event.target.value.replace(/\D/g, ''))}
                  style={{ letterSpacing: '0.4em' }}
                  required
                />
              </Field>

              <button type="submit" className="btn btn-primary btn-lg btn-block" disabled={busy}>
                {busy ? <Spinner light /> : <KeyRound size={18} />}
                {busy ? t('common.saving') : t('changePin.save')}
              </button>
            </form>
          </Card>

          <button
            type="button"
            className="btn btn-ghost btn-block small"
            style={{ marginTop: 12 }}
            onClick={() => logout()}
          >
            {t('auth.logout')}
          </button>
        </div>
      </main>
    </div>
  );
}
