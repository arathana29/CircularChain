import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { ArrowLeft, ArrowRight, Recycle } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { Spinner } from '../components/ui.jsx';
import LocationPicker from '../components/LocationPicker.jsx';

export default function RegisterCollector() {
  const { t, i18n } = useTranslation();
  const { registerCollector } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({
    name: '',
    phone: '',
    pin: '',
    village: '',
    city: '',
    district: '',
    state: '',
    preferredLanguage: i18n.resolvedLanguage || 'en',
    latitude: null,
    longitude: null,
    address: '',
  });
  const [location, setLocation] = useState({ latitude: null, longitude: null, address: '', city: '' });
  const [consent, setConsent] = useState(false);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  const set = (key) => (event) => setForm((prev) => ({ ...prev, [key]: event.target.value }));

  const submit = async (event) => {
    event.preventDefault();
    setError(null);
    if (!form.name.trim()) return setError(t('auth.name') + ' ' + t('common.required'));
    if (!/^[6-9]\d{9}$/.test(form.phone)) return setError(t('auth.phoneRule'));
    if (!/^\d{6}$/.test(form.pin)) return setError(t('changePin.sixDigits'));
    if (!consent) return setError(t('privacy.mustAccept'));

    setBusy(true);
    try {
      await registerCollector({
        name: form.name.trim(),
        phone: form.phone,
        pin: form.pin,
        village: form.village || null,
        city: location.city || form.city || null,
        district: form.district || null,
        state: form.state || null,
        preferredLanguage: form.preferredLanguage,
        latitude: location.latitude,
        longitude: location.longitude,
        consentAccepted: consent,
      });
      if (form.preferredLanguage !== i18n.resolvedLanguage) {
        i18n.changeLanguage(form.preferredLanguage);
      }
      navigate('/collector', { replace: true });
    } catch (err) {
      setError(err.message || t('common.somethingWentWrong'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="auth" style={{ gridTemplateColumns: '1fr' }}>
      <main className="auth-main" style={{ paddingTop: 28 }}>
        <div className="auth-card" style={{ width: 'min(620px, 100%)' }}>
          <Link to="/login" className="row small" style={{ gap: 6, marginBottom: 18 }}>
            <ArrowLeft size={15} /> {t('common.back')}
          </Link>

          <div className="row" style={{ gap: 10, marginBottom: 6 }}>
            <span className="brand-mark" style={{ background: 'var(--green-900)', color: '#fff' }}>
              <Recycle size={18} />
            </span>
            <span className="eyebrow">{t('auth.collector')}</span>
          </div>
          <h1>{t('auth.collectorTitle')}</h1>
          <p className="muted" style={{ marginTop: 6 }}>
            {t('auth.collectorSubtitle')}
          </p>

          <form className="form" onSubmit={submit} style={{ marginTop: 22 }} noValidate>
            {error ? (
              <div className="form-alert error" role="alert">
                {error}
              </div>
            ) : null}

            <div className="input-grid">
              <div className="field">
                <label htmlFor="name">{t('auth.name')}</label>
                <input id="name" className="input" value={form.name} onChange={set('name')} maxLength={120} required />
              </div>
              <div className="field">
                <label htmlFor="phone">{t('auth.phone')}</label>
                <input
                  id="phone"
                  className="input"
                  inputMode="numeric"
                  value={form.phone}
                  maxLength={10}
                  onChange={(event) => setForm({ ...form, phone: event.target.value.replace(/\D/g, '') })}
                  required
                />
              </div>
            </div>

            <div className="input-grid">
              <div className="field">
                <label htmlFor="pin">{t('auth.pin')}</label>
                <input
                  id="pin"
                  className="input pin-input"
                  type="password"
                  inputMode="numeric"
                  value={form.pin}
                  maxLength={6}
                  onChange={(event) => setForm({ ...form, pin: event.target.value.replace(/\D/g, '') })}
                  style={{ letterSpacing: '0.4em' }}
                  required
                />
                <span className="field-hint">{t('auth.pinHint')}</span>
              </div>
              <div className="field">
                <label htmlFor="language">{t('auth.preferredLanguage')}</label>
                <select
                  id="language"
                  className="select"
                  value={form.preferredLanguage}
                  onChange={(event) => {
                    setForm({ ...form, preferredLanguage: event.target.value });
                    i18n.changeLanguage(event.target.value);
                  }}
                >
                  <option value="en">English</option>
                  <option value="ta">தமிழ்</option>
                </select>
              </div>
            </div>

            <div className="input-grid">
              <div className="field">
                <label htmlFor="village">{t('auth.village')}</label>
                <input id="village" className="input" value={form.village} onChange={set('village')} maxLength={120} />
              </div>
              <div className="field">
                <label htmlFor="district">{t('auth.district')}</label>
                <input id="district" className="input" value={form.district} onChange={set('district')} maxLength={120} />
              </div>
            </div>

            <div className="field">
              <span className="label">{t('newLot.stepLocation')}</span>
              <LocationPicker value={location} onChange={setLocation} />
              <span className="field-hint">
                {t('auth.locationHint')}
              </span>
            </div>

            <div className="field">
              <label htmlFor="state">{t('auth.state')}</label>
              <input id="state" className="input" value={form.state} onChange={set('state')} maxLength={120} />
            </div>

            <label className="row small" style={{ gap: 10, alignItems: 'flex-start' }}>
              <input type="checkbox" checked={consent} onChange={(event) => setConsent(event.target.checked)} />
              <span>
                {t('privacy.consentPrefix')}{' '}
                <Link to="/privacy" target="_blank" rel="noreferrer">{t('privacy.noticeTitle')}</Link>.
              </span>
            </label>

            <button type="submit" className="btn btn-primary btn-lg btn-block" disabled={busy}>
              {busy ? <Spinner light /> : <ArrowRight size={18} />}
              {busy ? t('auth.creating') : t('auth.createAccount')}
            </button>
          </form>

          <p className="small muted center" style={{ marginTop: 16 }}>
            <Link to="/login">{t('auth.haveAccount')}</Link>
          </p>
        </div>
      </main>
    </div>
  );
}
