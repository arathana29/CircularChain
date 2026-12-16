import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { AlertTriangle, ArrowRight, CloudOff, Save, ShieldAlert } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { useSync } from '../../hooks/useSync.js';
import { listMaterials } from '../../services/materials.js';
import { createLot } from '../../services/lots.js';
import { classifyImage } from '../../services/ai.js';
import { savePendingLot } from '../../utils/db.js';
import { useToast } from '../../context/ToastContext.jsx';
import { Card, ErrorState, LoadingBlock, PageHead, Spinner } from '../../components/ui.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';
import PhotoUpload from '../../components/PhotoUpload.jsx';
import LocationPicker from '../../components/LocationPicker.jsx';
import AiSuggestion from '../../components/AiSuggestion.jsx';

export default function NewLot() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { push } = useToast();
  const { online, refreshPending, runSync } = useSync();
  const { data: materials, loading, error, reload } = useFetch(() => listMaterials(), []);

  const [materialId, setMaterialId] = useState(null);
  const [weight, setWeight] = useState('');
  const [notes, setNotes] = useState('');
  const [photo, setPhoto] = useState({ file: null, path: null, preview: null });
  const [location, setLocation] = useState({
    latitude: null,
    longitude: null,
    address: '',
    city: '',
  });
  const [errors, setErrors] = useState({});
  const [busy, setBusy] = useState(false);
  const [ai, setAi] = useState({ loading: false, result: null, error: null });
  const [aiAttempt, setAiAttempt] = useState(0);
  const materialRef = useRef(null);

  const selected = materials?.find((material) => material.id === materialId);

  // Preview classification runs only when a real file exists and the device is
  // online. It never runs from a stored label and never confirms the material.
  useEffect(() => {
    if (!photo.file || !online) {
      setAi({ loading: false, result: null, error: null });
      return undefined;
    }
    let cancelled = false;
    setAi({ loading: true, result: null, error: null });
    classifyImage(photo.file)
      .then((result) => {
        if (!cancelled) setAi({ loading: false, result, error: null });
      })
      .catch((err) => {
        if (!cancelled) setAi({ loading: false, result: null, error: err.message });
      });
    return () => {
      cancelled = true;
    };
  }, [photo.file, online, aiAttempt]);

  const confirmSuggestion = () => {
    if (!ai.result?.materialId) return;
    setMaterialId(ai.result.materialId);
    setErrors((prev) => ({ ...prev, material: null }));
  };

  const focusMaterials = () => {
    materialRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };

  const validate = () => {
    const next = {};
    if (!materialId) next.material = t('newLot.selectMaterialError');
    if (!weight || Number(weight) <= 0) next.weight = t('newLot.weightError');
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const storeOffline = async (clientUuid, reason = null) => {
    await savePendingLot({
      clientUuid,
      materialId,
      estimatedWeightKg: Number(weight),
      latitude: location.latitude ?? null,
      longitude: location.longitude ?? null,
      address: location.address || null,
      city: location.city || null,
      notes: notes || null,
      photoPath: photo.path || null,
      photoBlob: photo.path ? null : photo.file || null,
      createdAt: new Date().toISOString(),
      attempts: 0,
      lastError: reason,
    });
    await refreshPending();
  };

  const submit = async (event) => {
    event.preventDefault();
    if (!validate()) return;
    setBusy(true);
    const clientUuid = crypto.randomUUID();

    const payload = {
      clientUuid,
      materialId,
      estimatedWeightKg: Number(weight),
      latitude: location.latitude,
      longitude: location.longitude,
      address: location.address || null,
      city: location.city || null,
      photoPath: photo.path || null,
      notes: notes || null,
    };

    if (!online) {
      await storeOffline(clientUuid);
      setBusy(false);
      push(t('newLot.offlineSuccess'), 'warn');
      navigate('/collector/lots');
      return;
    }

    try {
      const created = await createLot(payload);
      push(t('newLot.success'));
      navigate(`/collector/matches/${created.id}`);
    } catch (err) {
      if (err.code === 'NETWORK' || err.code === 'TIMEOUT') {
        await storeOffline(clientUuid, err.message);
        push(t('newLot.offlineSuccess'), 'warn');
        navigate('/collector/lots');
      } else {
        push(err.message || t('common.somethingWentWrong'), 'error');
      }
    } finally {
      setBusy(false);
    }
  };

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  return (
    <>
      <PageHead title={t('newLot.title')} subtitle={t('newLot.subtitle')} />

      {!online ? (
        <div className="form-alert warn" style={{ marginBottom: 16 }}>
          <CloudOff size={17} />
          <span>
            {t('common.offline')} — {t('common.offlineHelp')}
          </span>
        </div>
      ) : null}

      <form onSubmit={submit} noValidate>
        <div className="split">
          <div className="stack">
            <Card>
              <div ref={materialRef} className="card-title" style={{ marginBottom: 12 }}>
                {t('newLot.stepMaterial')}
              </div>
              <div className="grid grid-2" style={{ gap: 10 }}>
                {(materials || []).map((material) => (
                  <button
                    key={material.id}
                    type="button"
                    className={`material-option ${materialId === material.id ? 'selected' : ''}`}
                    onClick={() => {
                      setMaterialId(material.id);
                      setErrors((prev) => ({ ...prev, material: null }));
                    }}
                    aria-pressed={materialId === material.id}
                  >
                    <span className="tile-icon" style={{ width: 38, height: 38 }}>
                      <MaterialIcon code={material.code} size={19} />
                    </span>
                    <span className="grow" style={{ textAlign: 'left' }}>
                      <span className="name" style={{ display: 'block' }}>
                        {t(`materials.${material.code}`, material.name)}
                      </span>
                      {material.hazardous ? (
                        <span className="badge badge-amber" style={{ marginTop: 4 }}>
                          <ShieldAlert size={11} /> {t('safety.hazardBadge')}
                        </span>
                      ) : null}
                    </span>
                  </button>
                ))}
              </div>
              {errors.material ? <div className="field-error" style={{ marginTop: 8 }}>{errors.material}</div> : null}

              {selected?.hazardous ? (
                <div className="form-alert warn" style={{ marginTop: 12 }}>
                  <AlertTriangle size={16} />
                  <div>
                    <div>{t('newLot.hazardWarning')}</div>
                    <button
                      type="button"
                      className="btn btn-sm btn-ghost"
                      style={{ paddingLeft: 0 }}
                      onClick={() => navigate('/collector/safety')}
                    >
                      {t('newLot.viewSafety')} <ArrowRight size={14} />
                    </button>
                  </div>
                </div>
              ) : null}
            </Card>

            <Card>
              <div className="card-title" style={{ marginBottom: 12 }}>
                {t('newLot.stepPhoto')}
              </div>
              <PhotoUpload
                value={photo}
                onChange={(next) => setPhoto((prev) => ({ ...prev, ...next }))}
                disabled={busy}
              />
              {photo.file ? (
                <div style={{ marginTop: 14 }}>
                  <AiSuggestion
                    loading={ai.loading}
                    result={ai.result}
                    error={ai.error}
                    onRetry={() => setAiAttempt((value) => value + 1)}
                    onConfirm={confirmSuggestion}
                    onCorrect={focusMaterials}
                    busy={busy}
                  />
                </div>
              ) : null}
            </Card>

            <Card>
              <div className="card-title" style={{ marginBottom: 12 }}>
                {t('newLot.stepWeight')}
              </div>
              <div className="field">
                <label htmlFor="weight">{t('newLot.weightLabel')}</label>
                <input
                  id="weight"
                  className={`input ${errors.weight ? 'error' : ''}`}
                  type="number"
                  inputMode="decimal"
                  min="0.1"
                  max="5000"
                  step="0.1"
                  value={weight}
                  onChange={(event) => {
                    setWeight(event.target.value);
                    setErrors((prev) => ({ ...prev, weight: null }));
                  }}
                  placeholder="12.5"
                  style={{ fontSize: '1.2rem', padding: '14px' }}
                />
                {errors.weight ? (
                  <span className="field-error">{errors.weight}</span>
                ) : (
                  <span className="field-hint">{t('newLot.weightHint')}</span>
                )}
              </div>
            </Card>

            <Card>
              <div className="card-title" style={{ marginBottom: 12 }}>
                {t('newLot.stepLocation')}
              </div>
              <LocationPicker value={location} onChange={setLocation} />
            </Card>

            <Card>
              <div className="field">
                <label htmlFor="notes">{t('newLot.notesLabel')}</label>
                <textarea
                  id="notes"
                  className="textarea"
                  value={notes}
                  onChange={(event) => setNotes(event.target.value)}
                  placeholder={t('newLot.notesHint')}
                  maxLength={500}
                />
              </div>
            </Card>
          </div>

          <Card style={{ position: 'sticky', top: 84 }}>
            <div className="card-title">{t('common.estimated')}</div>
            <div className="stack-sm" style={{ marginTop: 12 }}>
              <div className="row-between small">
                <span className="muted">{t('lots.material')}</span>
                <strong>{selected ? t(`materials.${selected.code}`, selected.name) : '—'}</strong>
              </div>
              <div className="row-between small">
                <span className="muted">{t('common.weight')}</span>
                <strong className="nums">{weight ? `${weight} kg` : '—'}</strong>
              </div>
              <div className="row-between small">
                <span className="muted">{t('lots.location')}</span>
                <strong>{location.city || location.address || '—'}</strong>
              </div>
              <hr className="divider" />
              <div className="small muted">
                {online ? t('newLot.serverSaved') : t('newLot.phoneSaved')}
              </div>
            </div>

            <button type="submit" className="btn btn-primary btn-lg btn-block" style={{ marginTop: 18 }} disabled={busy}>
              {busy ? <Spinner light /> : <Save size={19} />}
              {busy ? t('newLot.saving') : t('newLot.submit')}
            </button>

            {!online && runSync ? (
              <span className="field-hint" style={{ marginTop: 8, display: 'block' }}>
                {t('common.pendingSync')}
              </span>
            ) : null}
          </Card>
        </div>
      </form>
    </>
  );
}
