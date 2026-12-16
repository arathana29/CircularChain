import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { ArrowLeft, Lock, Save } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { editLot, getLot } from '../../services/lots.js';
import { listMaterials } from '../../services/materials.js';
import { useToast } from '../../context/ToastContext.jsx';
import {
  Card,
  ErrorState,
  Field,
  LoadingBlock,
  Modal,
  PageHead,
  Spinner,
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import LocationPicker from '../../components/LocationPicker.jsx';
import { formatNumber, photoUrl } from '../../utils/format.js';
import { newRequestId } from '../../utils/adjustment.js';
import { buildLotEditPayload, initialLotEditForm, validateLotEdit } from '../../utils/lotEdit.js';

export default function EditLot() {
  const { t } = useTranslation();
  const { id } = useParams();
  const navigate = useNavigate();
  const { push } = useToast();
  const { data: lot, loading, error, reload } = useFetch(() => getLot(id), [id]);
  const { data: materials, loading: materialsLoading, error: materialsError, reload: reloadMaterials } =
    useFetch(() => listMaterials(), []);

  const [form, setForm] = useState(null);
  const [formError, setFormError] = useState(null);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [confirmMaterialChange, setConfirmMaterialChange] = useState(false);
  const [submissionId, setSubmissionId] = useState(null);
  const [submitBusy, setSubmitBusy] = useState(false);
  const [submitError, setSubmitError] = useState(null);

  useEffect(() => {
    if (lot) {
      setForm(initialLotEditForm(lot));
      setFormError(null);
      setSubmissionId(null);
      setConfirmMaterialChange(false);
    }
  }, [lot?.id]); // eslint-disable-line react-hooks/exhaustive-deps

  if (loading || (materialsLoading && !materials)) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;
  if (materialsError && !materials) {
    return <ErrorState message={materialsError.message} onRetry={reloadMaterials} retryLabel={t('common.retry')} />;
  }
  if (!lot || !form) return null;

  const update = (patch) => {
    setForm((prev) => ({ ...prev, ...patch }));
    setSubmissionId(null);
    setFormError(null);
  };

  const currentMaterialId = lot.items?.[0]?.materialId;
  const materialChanged = Number(form.materialId) !== Number(currentMaterialId);
  const selectedMaterial = (materials || []).find((material) => material.id === Number(form.materialId));
  const selectedMaterialName = selectedMaterial
    ? t(`materials.${selectedMaterial.code}`, selectedMaterial.name)
    : '—';
  const photo = photoUrl(lot.photoPath || lot.items?.[0]?.photoPath);

  const review = (event) => {
    event.preventDefault();
    setFormError(null);
    const code = validateLotEdit(form);
    if (code) {
      setFormError(t(`edit.errors.${code}`));
      return;
    }
    if (!submissionId) setSubmissionId(newRequestId());
    setSubmitError(null);
    setConfirmMaterialChange(false);
    setConfirmOpen(true);
  };

  const save = async () => {
    if (submitBusy || !submissionId) return;
    if (materialChanged && !confirmMaterialChange) return;
    setSubmitBusy(true);
    setSubmitError(null);
    try {
      await editLot(lot.id, buildLotEditPayload({
        form,
        lot,
        requestId: submissionId,
        confirmMaterialChange: materialChanged && confirmMaterialChange,
      }));
      push(t('edit.success'));
      setConfirmOpen(false);
      navigate(`/collector/lots/${lot.id}`);
    } catch (err) {
      const fallback = err.message || t('common.somethingWentWrong');
      const message = err.code ? t(`edit.serverErrors.${err.code}`, fallback) : fallback;
      setSubmitError(message);
      push(message, 'error');
    } finally {
      setSubmitBusy(false);
    }
  };

  return (
    <>
      <Link to={`/collector/lots/${lot.id}`} className="row small" style={{ gap: 6, marginBottom: 14 }}>
        <ArrowLeft size={15} /> {t('lots.lot')}
      </Link>

      <PageHead
        title={t('edit.title')}
        subtitle={t('edit.subtitle')}
        actions={<StatusBadge status={lot.status} />}
      />

      {!lot.editable ? (
        <Card>
          <div className="row" style={{ gap: 10 }}>
            <Lock size={18} className="muted" />
            <div>
              <div className="strong">{t('lots.editBlocked')}</div>
              <div className="small muted">{t('lots.editBlockedHint')}</div>
            </div>
          </div>
          <Link className="btn btn-secondary btn-sm" to={`/collector/lots/${lot.id}`} style={{ marginTop: 14 }}>
            {t('lots.open')}
          </Link>
        </Card>
      ) : (
        <form onSubmit={review} noValidate>
          <div className="split">
            <div className="stack">
              <Card>
                <div className="card-title" style={{ marginBottom: 12 }}>{t('edit.detailsTitle')}</div>
                <div className="form">
                  <Field label={t('lots.material')} htmlFor="edit-material">
                    <select
                      id="edit-material"
                      className="select"
                      value={form.materialId}
                      onChange={(event) => update({ materialId: event.target.value })}
                    >
                      {(materials || []).map((material) => (
                        <option key={material.id} value={material.id}>
                          {t(`materials.${material.code}`, material.name)}
                        </option>
                      ))}
                    </select>
                  </Field>
                  {materialChanged ? (
                    <div className="form-alert warn">
                      <div className="small">{t('edit.materialNotice')}</div>
                    </div>
                  ) : null}

                  <Field
                    label={t('newLot.weightLabel')}
                    hint={t('newLot.weightHint')}
                    htmlFor="edit-weight"
                  >
                    <input
                      id="edit-weight"
                      className="input"
                      type="number"
                      inputMode="decimal"
                      min="0.1"
                      max="5000"
                      step="0.1"
                      value={form.estimatedWeightKg}
                      onChange={(event) => update({ estimatedWeightKg: event.target.value })}
                    />
                  </Field>

                  <Field label={t('newLot.notesLabel')} htmlFor="edit-notes">
                    <textarea
                      id="edit-notes"
                      className="textarea"
                      value={form.notes}
                      onChange={(event) => update({ notes: event.target.value })}
                      placeholder={t('newLot.notesHint')}
                      maxLength={500}
                    />
                  </Field>
                </div>
              </Card>

              <Card>
                <div className="card-title" style={{ marginBottom: 12 }}>{t('newLot.stepLocation')}</div>
                <LocationPicker
                  value={{
                    address: form.address,
                    city: form.city,
                    latitude: form.latitude,
                    longitude: form.longitude,
                  }}
                  onChange={(next) => update({
                    address: next.address ?? '',
                    city: next.city ?? '',
                    latitude: next.latitude ?? null,
                    longitude: next.longitude ?? null,
                  })}
                />
                <div className="input-grid" style={{ marginTop: 12 }}>
                  <div className="field">
                    <label htmlFor="edit-district">{t('edit.districtLabel')}</label>
                    <input
                      id="edit-district"
                      className="input"
                      value={form.district}
                      maxLength={120}
                      onChange={(event) => update({ district: event.target.value })}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="edit-state">{t('edit.stateLabel')}</label>
                    <input
                      id="edit-state"
                      className="input"
                      value={form.state}
                      maxLength={120}
                      onChange={(event) => update({ state: event.target.value })}
                    />
                  </div>
                </div>
              </Card>

              <Card>
                <div className="card-title" style={{ marginBottom: 12 }}>{t('edit.reasonTitle')}</div>
                <Field label={t('edit.reasonLabel')} hint={t('edit.reasonHint')} htmlFor="edit-reason">
                  <textarea
                    id="edit-reason"
                    className="textarea"
                    value={form.reason}
                    maxLength={300}
                    onChange={(event) => update({ reason: event.target.value })}
                    placeholder={t('edit.reasonPlaceholder')}
                  />
                </Field>
              </Card>
            </div>

            <div className="stack">
              <Card>
                <div className="card-title">{t('edit.photoTitle')}</div>
                {photo ? (
                  <img
                    src={photo}
                    alt={t('lots.photo')}
                    style={{ width: '100%', maxHeight: 220, objectFit: 'cover', borderRadius: 12, marginTop: 10 }}
                  />
                ) : (
                  <p className="small muted" style={{ marginTop: 10 }}>{t('lots.noPhoto')}</p>
                )}
                <p className="small muted" style={{ marginTop: 10 }}>{t('edit.photoLocked')}</p>
              </Card>

              <Card>
                <div className="card-title" style={{ marginBottom: 10 }}>{t('edit.summaryTitle')}</div>
                <div className="stack-sm">
                  <div className="row-between small">
                    <span className="muted">{t('lots.material')}</span>
                    <strong>{selectedMaterialName}</strong>
                  </div>
                  <div className="row-between small">
                    <span className="muted">{t('common.weight')}</span>
                    <strong className="nums">
                      {form.estimatedWeightKg ? `${formatNumber(form.estimatedWeightKg)} kg` : '—'}
                    </strong>
                  </div>
                  <div className="row-between small">
                    <span className="muted">{t('lots.location')}</span>
                    <strong>{form.city || form.address || '—'}</strong>
                  </div>
                </div>
                {formError ? (
                  <div className="form-alert error" role="alert" style={{ marginTop: 12 }}>{formError}</div>
                ) : null}
                <button type="submit" className="btn btn-primary btn-block" style={{ marginTop: 16 }} disabled={submitBusy}>
                  <Save size={17} /> {t('edit.review')}
                </button>
              </Card>
            </div>
          </div>
        </form>
      )}

      <Modal
        open={confirmOpen}
        onClose={() => {
          if (!submitBusy) setConfirmOpen(false);
        }}
        title={t('edit.confirmTitle')}
      >
        <div className="form">
          <div className="form-alert warn">{t('edit.confirmText')}</div>
          {materialChanged ? (
            <>
              <div className="small">{t('edit.materialNotice')}</div>
              <label className="row small" style={{ gap: 8, alignItems: 'flex-start' }}>
                <input
                  type="checkbox"
                  checked={confirmMaterialChange}
                  onChange={(event) => setConfirmMaterialChange(event.target.checked)}
                  disabled={submitBusy}
                />
                <span>{t('edit.materialConfirmCheckbox', { material: selectedMaterialName })}</span>
              </label>
            </>
          ) : null}
          {submitError ? <div className="form-alert error" role="alert">{submitError}</div> : null}
          <div className="modal-actions">
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setConfirmOpen(false)}
              disabled={submitBusy}
            >
              {t('common.cancel')}
            </button>
            <button
              type="button"
              className="btn btn-primary"
              onClick={save}
              disabled={submitBusy || (materialChanged && !confirmMaterialChange)}
            >
              {submitBusy ? <Spinner light /> : null} {t('edit.confirmSave')}
            </button>
          </div>
        </div>
      </Modal>
    </>
  );
}
