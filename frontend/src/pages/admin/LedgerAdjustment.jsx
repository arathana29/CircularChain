import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { AlertTriangle, FileSearch, Scale } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { adjustLedger, getAdminLot, listLots as getAdminLotList } from '../../services/admin.js';
import { useToast } from '../../context/ToastContext.jsx';
import {
  Badge,
  Card,
  EmptyState,
  ErrorState,
  Field,
  LoadingBlock,
  Modal,
  PageHead,
  SectionHead,
  Spinner,
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import { formatDateTime, formatMoney, formatNumber, shortId } from '../../utils/format.js';
import { newRequestId, validateAdjustment } from '../../utils/adjustment.js';

export default function AdminLedgerAdjustment() {
  const { t } = useTranslation();
  const { push } = useToast();
  const { data: recent, loading: recentLoading, error: recentError, reload: reloadRecent } =
    useFetch(() => getAdminLotList(), []);
  const [lotIdInput, setLotIdInput] = useState('');
  const [context, setContext] = useState(null);
  const [lookupBusy, setLookupBusy] = useState(false);
  const [lookupError, setLookupError] = useState(null);
  const [amount, setAmount] = useState('');
  const [reason, setReason] = useState('');
  const [formError, setFormError] = useState(null);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [submissionId, setSubmissionId] = useState(null);
  const [submitBusy, setSubmitBusy] = useState(false);
  const [submitError, setSubmitError] = useState(null);

  // Imported lazily below to keep the form's own fetch state simple.
  const loadLot = async (rawId) => {
    const id = Number(rawId);
    if (!Number.isInteger(id) || id <= 0) {
      setLookupError(t('admin.adjustmentFindFirst'));
      return;
    }
    setLookupBusy(true);
    setLookupError(null);
    setFormError(null);
    try {
      const result = await getAdminLot(id);
      setContext(result);
      setLotIdInput(String(id));
    } catch (err) {
      setContext(null);
      setLookupError(err.message || t('common.somethingWentWrong'));
    } finally {
      setLookupBusy(false);
    }
  };

  const lookup = async (event) => {
    event.preventDefault();
    await loadLot(lotIdInput);
  };

  const review = (event) => {
    event.preventDefault();
    setFormError(null);
    if (!context?.lot) {
      setFormError(t('admin.adjustmentLoadFirst'));
      return;
    }
    if (!context.lot.recyclerName) {
      setFormError(t('admin.adjustmentNoRecycler'));
      return;
    }
    const code = validateAdjustment({ amount, reason });
    if (code) {
      setFormError(t(`admin.adjustmentErrors.${code}`));
      return;
    }
    if (!submissionId) setSubmissionId(newRequestId());
    setSubmitError(null);
    setConfirmOpen(true);
  };

  const submit = async () => {
    if (!submissionId || submitBusy) return;
    setSubmitBusy(true);
    setSubmitError(null);
    try {
      await adjustLedger({
        lotId: context.lot.id,
        amount: Number(amount),
        reason: reason.trim(),
        requestId: submissionId,
      });
      push(t('admin.adjustmentSaved'));
      setConfirmOpen(false);
      setSubmissionId(null);
      setAmount('');
      setReason('');
      await loadLot(context.lot.id);
    } catch (err) {
      setSubmitError(err.message || t('common.somethingWentWrong'));
    } finally {
      setSubmitBusy(false);
    }
  };

  if (recentLoading && !recent) return <LoadingBlock label={t('common.loading')} />;
  if (recentError && !recent) {
    return <ErrorState message={recentError.message} onRetry={reloadRecent} retryLabel={t('common.retry')} />;
  }

  const ledgerEntries = context?.ledgerEntries || [];
  const recentLots = recent?.items || [];

  return (
    <>
      <PageHead title={t('admin.adjustmentTitle')} subtitle={t('admin.adjustmentSub')} />

      <div className="form-alert warn" style={{ marginBottom: 18 }}>
        <AlertTriangle size={17} />
        <div className="small">{t('admin.adjustmentNotice')}</div>
      </div>

      <div className="split reverse">
        <Card>
          <div className="card-title" style={{ marginBottom: 12 }}>
            {t('admin.adjustmentFindTitle')}
          </div>
          <form className="form" onSubmit={lookup}>
            <Field label={t('admin.adjustmentLotId')} hint={t('admin.adjustmentLotHint')}>
              <div className="row" style={{ gap: 8 }}>
                <input
                  className="input"
                  type="number"
                  min="1"
                  step="1"
                  value={lotIdInput}
                  aria-label={t('admin.adjustmentLotId')}
                  onChange={(event) => setLotIdInput(event.target.value)}
                  required
                />
                <button type="submit" className="btn btn-secondary" disabled={lookupBusy}>
                  {lookupBusy ? <Spinner /> : <FileSearch size={16} />} {t('admin.adjustmentLoad')}
                </button>
              </div>
            </Field>
          </form>
          {lookupError ? <div className="form-alert error" role="alert">{lookupError}</div> : null}

          {recentLots.length ? (
            <div style={{ marginTop: 16 }}>
              <div className="small muted" style={{ marginBottom: 6 }}>
                {t('admin.adjustmentRecent')}
              </div>
              <div className="row" style={{ gap: 6, flexWrap: 'wrap' }}>
                {recentLots.slice(0, 10).map((lot) => (
                  <button
                    key={lot.id}
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => loadLot(lot.id)}
                  >
                    {shortId(lot.id)} · {lot.collectorName}
                  </button>
                ))}
              </div>
            </div>
          ) : null}

          {context?.lot ? (
            <div className="stack" style={{ marginTop: 20 }}>
              <div className="row-between">
                <span className="card-title">{shortId(context.lot.id)}</span>
                <StatusBadge status={context.lot.status} />
              </div>
              <div className="small">
                <span className="muted">{t('admin.adjustmentCollectorAccount')}: </span>
                <strong>{context.lot.collectorName}</strong>
                <span className="muted nums"> · #{context.lot.collectorId}</span>
              </div>
              <div className="row-small small muted" style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
                <span>{context.lot.materialNames}</span>
                <span className="nums">{formatNumber(context.lot.estimatedWeightKg)} kg</span>
                <span>{context.lot.city || '—'}</span>
              </div>
              <div className="small">
                <span className="muted">{t('lots.recycler')}: </span>
                {context.lot.recyclerName || <Badge tone="amber">{t('admin.adjustmentNoRecyclerShort')}</Badge>}
              </div>
            </div>
          ) : (
            <p className="small muted" style={{ marginTop: 16 }}>
              {t('admin.adjustmentPickHint')}
            </p>
          )}
        </Card>

        <div className="stack">
          <Card>
            <div className="card-title" style={{ marginBottom: 12 }}>
              {t('admin.adjustmentFormTitle')}
            </div>
            <form className="form" onSubmit={review}>
              {formError ? <div className="form-alert error" role="alert">{formError}</div> : null}
              <Field label={t('admin.adjustmentAmount')} hint={t('admin.adjustmentAmountHint')}>
                <input
                  className="input"
                  type="number"
                  step="0.01"
                  value={amount}
                  aria-label={t('admin.adjustmentAmount')}
                  onChange={(event) => {
                    setAmount(event.target.value);
                    setSubmissionId(null);
                  }}
                  required
                />
              </Field>
              <Field label={t('admin.adjustmentReason')}>
                <textarea
                  className="textarea"
                  value={reason}
                  onChange={(event) => {
                    setReason(event.target.value);
                    setSubmissionId(null);
                  }}
                  maxLength={200}
                  aria-label={t('admin.adjustmentReason')}
                  placeholder={t('admin.adjustmentReasonPlaceholder')}
                  required
                />
              </Field>
              <button type="submit" className="btn btn-primary" disabled={submitBusy}>
                <Scale size={16} /> {t('admin.adjustmentReview')}
              </button>
            </form>
          </Card>

          <Card>
            <SectionHead
              title={
                <span className="row" style={{ gap: 8 }}>
                  <Scale size={17} /> {t('admin.adjustmentExistingEntries')}
                </span>
              }
              action={<Badge tone="grey">{ledgerEntries.length}</Badge>}
            />
            {!context?.lot ? (
              <span className="small muted">{t('admin.adjustmentPickHint')}</span>
            ) : ledgerEntries.length === 0 ? (
              <EmptyState
                icon={<Scale size={22} />}
                title={t('admin.adjustmentNoEntries')}
                text={t('admin.adjustmentNoEntriesText')}
              />
            ) : (
              <div className="list">
                {ledgerEntries.map((entry) => (
                  <div className="list-row" key={entry.id}>
                    <div className="list-main">
                      <div className="list-title small">
                        <Badge tone={entry.entryType === 'ADJUSTMENT' ? 'amber' : 'green'}>
                          {entry.entryType === 'ADJUSTMENT'
                            ? t('earnings.entryAdjustment')
                            : t('earnings.entryEarning')}
                        </Badge>{' '}
                        <span className="nums">{formatMoney(entry.amount)}</span>
                      </div>
                      <div className="list-sub">{entry.description}</div>
                      <div className="tiny muted">{formatDateTime(entry.createdAt)}</div>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Card>
        </div>
      </div>

      <Modal
        open={confirmOpen}
        onClose={() => {
          if (!submitBusy) setConfirmOpen(false);
        }}
        title={t('admin.adjustmentConfirmTitle')}
      >
        <div className="form">
          <div className="form-alert warn">{t('admin.adjustmentConfirmText')}</div>
          {context?.lot ? (
            <div className="small">
              <div>
                <span className="muted">{t('lots.lot')}: </span>
                <strong>{shortId(context.lot.id)}</strong>
              </div>
              <div>
                <span className="muted">{t('admin.adjustmentCollectorAccount')}: </span>
                <strong>{context.lot.collectorName}</strong>
              </div>
              <div>
                <span className="muted">{t('admin.adjustmentAmount')}: </span>
                <strong className="nums">{formatMoney(Number(amount))}</strong>
              </div>
              <div>
                <span className="muted">{t('admin.adjustmentReason')}: </span>
                <span>{reason.trim()}</span>
              </div>
            </div>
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
            <button type="button" className="btn btn-primary" onClick={submit} disabled={submitBusy}>
              {submitBusy ? <Spinner light /> : null} {t('admin.adjustmentConfirm')}
            </button>
          </div>
        </div>
      </Modal>
    </>
  );
}
