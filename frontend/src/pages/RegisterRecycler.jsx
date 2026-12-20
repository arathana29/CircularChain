import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { ArrowLeft, ArrowRight, ShieldCheck } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { Spinner } from '../components/ui.jsx';
import LanguageSwitcher from '../components/LanguageSwitcher.jsx';
import { listMaterials } from '../services/materials.js';
import MaterialIcon from '../components/MaterialIcon.jsx';
import LocationPicker from '../components/LocationPicker.jsx';

export default function RegisterRecycler() {
  const { t } = useTranslation();
  const { registerRecycler } = useAuth();
  const navigate = useNavigate();
  const [materials, setMaterials] = useState([]);
  const [selected, setSelected] = useState([]);
  const [location, setLocation] = useState({ latitude: null, longitude: null, address: '', city: '' });
  const [form, setForm] = useState({
    name: '',
    phone: '',
    pin: '',
    authorizationNo: '',
    contactPerson: '',
    address: '',
    state: '',
  });
  const [consent, setConsent] = useState(false);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    listMaterials().then(setMaterials).catch(() => setMaterials([]));
  }, []);

  const set = (key) => (event) => setForm((prev) => ({ ...prev, [key]: event.target.value }));

  const toggleMaterial = (id) => {
    setSelected((prev) => (prev.includes(id) ? prev.filter((value) => value !== id) : [...prev, id]));
  };

  const submit = async (event) => {
    event.preventDefault();
    setError(null);
    if (!form.name.trim()) return setError(t('auth.businessName') + ' ' + t('common.required'));
    if (!/^[6-9]\d{9}$/.test(form.phone)) return setError(t('auth.phoneRule'));
    if (!form.authorizationNo.trim()) return setError(t('auth.authorizationNo') + ' ' + t('common.required'));
    if (!/^\d{6}$/.test(form.pin)) return setError(t('changePin.sixDigits'));
    if (!consent) return setError(t('privacy.mustAccept'));
    if (location.latitude == null || location.longitude == null) {
      return setError(t('auth.locationRequired'));
    }
    if (selected.length === 0) return setError(t('auth.materialsAccepted') + ' ' + t('common.required'));

    setBusy(true);
    try {
      await registerRecycler({
        name: form.name.trim(),
        phone: form.phone,
        pin: form.pin,
        authorizationNo: form.authorizationNo.trim(),
        contactPerson: form.contactPerson || null,
        address: location.address || form.address || null,
        city: location.city || null,
        state: form.state || null,
        latitude: location.latitude,
        longitude: location.longitude,
        materialIds: selected,
        consentAccepted: consent,
      });
      navigate('/recycler', { replace: true });
    } catch (err) {
      setError(err.message || t('common.somethingWentWrong'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="auth" style={{ gridTemplateColumns: '1fr' }}>
      <main className="auth-main" style={{ paddingTop: 28 }}>
        <div className="auth-card" style={{ width: 'min(680px, 100%)' }}>
          <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: 12 }}>
            <LanguageSwitcher compact />
          </div>
          <Link to="/login" className="row small" style={{ gap: 6, marginBottom: 18 }}>
            <ArrowLeft size={15} /> {t('common.back')}
          </Link>

          <div className="row" style={{ gap: 10, marginBottom: 6 }}>
            <span className="brand-mark" style={{ background: 'var(--green-900)', color: '#fff' }}>
              <ShieldCheck size={18} />
            </span>
            <span className="eyebrow">{t('auth.recycler')}</span>
          </div>
          <h1>{t('auth.recyclerTitle')}</h1>
          <p className="muted" style={{ marginTop: 6 }}>
            {t('auth.recyclerSubtitle')}
          </p>

          <form className="form" onSubmit={submit} style={{ marginTop: 22 }} noValidate>
            {error ? (
              <div className="form-alert error" role="alert">
                {error}
              </div>
            ) : null}

            <div className="input-grid">
              <div className="field">
                <label htmlFor="bname">{t('auth.businessName')}</label>
                <input id="bname" className="input" value={form.name} onChange={set('name')} maxLength={160} required />
              </div>
              <div className="field">
                <label htmlFor="rphone">{t('auth.phone')}</label>
                <input
                  id="rphone"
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
                <label htmlFor="authno">{t('auth.authorizationNo')}</label>
                <input
                  id="authno"
                  className="input"
                  value={form.authorizationNo}
                  onChange={set('authorizationNo')}
                  maxLength={80}
                  placeholder="TNPCB/2024/E/118"
                  required
                />
                <span className="field-hint">{t('auth.authorizationHint')}</span>
              </div>
              <div className="field">
                <label htmlFor="contact">{t('auth.contactPerson')}</label>
                <input id="contact" className="input" value={form.contactPerson} onChange={set('contactPerson')} maxLength={120} />
              </div>
            </div>

            <div className="input-grid">
              <div className="field">
                <label htmlFor="rpin">{t('auth.pin')}</label>
                <input
                  id="rpin"
                  className="input pin-input"
                  type="password"
                  inputMode="numeric"
                  value={form.pin}
                  maxLength={6}
                  onChange={(event) => setForm({ ...form, pin: event.target.value.replace(/\D/g, '') })}
                  style={{ letterSpacing: '0.4em' }}
                  required
                />
              </div>
              <div className="field">
                <label htmlFor="rstate">{t('auth.state')}</label>
                <input id="rstate" className="input" value={form.state} onChange={set('state')} maxLength={120} />
              </div>
            </div>

            <div className="field">
              <span className="label">{t('auth.address')} / {t('newLot.stepLocation')}</span>
              <LocationPicker value={location} onChange={setLocation} />
            </div>

            <div className="field">
              <span className="label">{t('auth.materialsAccepted')}</span>
              <div className="grid grid-2" style={{ gap: 10 }}>
                {materials.map((material) => (
                  <button
                    key={material.id}
                    type="button"
                    className={`material-option ${selected.includes(material.id) ? 'selected' : ''}`}
                    onClick={() => toggleMaterial(material.id)}
                    aria-pressed={selected.includes(material.id)}
                  >
                    <span className="tile-icon" style={{ width: 34, height: 34 }}>
                      <MaterialIcon code={material.code} size={17} />
                    </span>
                    <span className="grow">
                      <span className="name">{t(`materials.${material.code}`, material.name)}</span>
                    </span>
                    {selected.includes(material.id) ? <span className="badge badge-green">✓</span> : null}
                  </button>
                ))}
              </div>
              <span className="field-hint">{t('auth.materialsHint')}</span>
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
