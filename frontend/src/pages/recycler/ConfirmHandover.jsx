import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { ArrowLeft, AlertTriangle, CheckCircle2, Receipt, Clock } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { confirmHandover, getIncoming } from '../../services/recycler.js';
import { useToast } from '../../context/ToastContext.jsx';
import {
  Badge,
  Card,
  ConfirmDialog,
  EmptyState,
  Field,
  LoadingBlock,
  PageHead,
  Spinner,
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';
import { formatDateTime, formatMoney, formatNumber, shortId } from '../../utils/format.js';

const PAYMENT_MODES = ['CASH', 'UPI', 'BANK_TRANSFER'];

export default function ConfirmHandover() {
  const { id } = useParams();
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { push } = useToast();
  const { data: lot, loading, error, reload } = useFetch(() => getIncoming(id), [id]);

  const [form, setForm] = useState({ actualWeightKg: '', finalPricePerKg: '', paymentMode: 'UPI', note: '' });
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState(null);

  useEffect(() => {
    if (lot) {
      setForm((prev) => ({
        ...prev,
        actualWeightKg: prev.actualWeightKg || String(lot.estimatedWeightKg ?? ''),
        finalPricePerKg: prev.finalPricePerKg || String(lot.expectedPricePerKg ?? ''),
      }));
    }
  }, [lot]);

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) {
    return (
      <EmptyState
        title={t('recycler.notFound')}
        text={t('recycler.notAssigned')}
        action={<Link className="btn btn-primary" to="/recycler/lots">{t('nav.incoming')}</Link>}
      />
    );
  }

  const total = Number(form.actualWeightKg || 0) * Number(form.finalPricePerKg || 0);
  const pending = lot.handover?.status === 'PENDING_CONFIRMATION';
  const completed = lot.handover?.status === 'COMPLETED';
  const disputed = lot.handover?.status === 'DISPUTED';

  const submit = (event) => {
    event.preventDefault();
    if (Number(form.actualWeightKg) <= 0) return setFormError(t('newLot.weightError'));
    if (Number(form.finalPricePerKg) <= 0) return setFormError(t('price.offerHint'));
    setFormError(null);
    setConfirmOpen(true);
  };

  const confirm = async () => {
    setBusy(true);
    try {
      const result = await confirmHandover(id, {
        actualWeightKg: Number(form.actualWeightKg),
        finalPricePerKg: Number(form.finalPricePerKg),
        paymentMode: form.paymentMode,
        note: form.note || null,
      });
      push(result?.priceWarning ? result.priceWarning : t('recycler.submittedPending'), result?.priceWarning ? 'warn' : 'success');
      navigate('/recycler/lots', { replace: true });
    } catch (err) {
      push(err.message || t('recycler.confirmError'), 'error');
      setConfirmOpen(false);
      reload();
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <Link to="/recycler/lots" className="row small" style={{ gap: 6, marginBottom: 14 }}>
        <ArrowLeft size={15} /> {t('nav.incoming')}
      </Link>

      <PageHead
        title={t('recycler.confirmTitle')}
        subtitle={t('recycler.confirmSub')}
        actions={<StatusBadge status={lot.status} />}
      />

      <div className="split">
        <Card>
          <div className="row" style={{ gap: 14, marginBottom: 16 }}>
            <span className="list-thumb" style={{ width: 54, height: 54 }}>
              <MaterialIcon code={lot.items?.[0]?.materialCode} size={22} />
            </span>
            <div>
              <div className="strong">
                {shortId(lot.lotId)} ·{' '}
                {lot.items?.map((item) => t(`materials.${item.materialCode}`, item.materialName)).join(', ')}
              </div>
              <div className="small muted">
                {lot.collectorName} · {lot.collectorPhone} · {formatDateTime(lot.createdAt)}
              </div>
            </div>
          </div>

          {pending || completed || disputed ? (
            <div className="stack-sm">
              <div className="form-alert warn">
                <Clock size={16} />
                {pending
                  ? t('recycler.waitingCollector')
                  : disputed
                    ? t('recycler.collectorRejected')
                    : t('recycler.completedBoth')}
              </div>
              {lot.handover ? (
                <>
                  <div className="row-between small">
                    <span className="muted">{t('recycler.actualWeight')}</span>
                    <strong className="nums">{formatNumber(lot.handover.actualWeightKg)} kg</strong>
                  </div>
                  <div className="row-between small">
                    <span className="muted">{t('recycler.finalPrice')}</span>
                    <strong className="nums">{formatMoney(lot.handover.finalPricePerKg)}/kg</strong>
                  </div>
                  <div className="row-between">
                    <span className="small strong">{t('recycler.computedTotal')}</span>
                    <strong className="nums" style={{ fontSize: '1.3rem' }}>{formatMoney(lot.handover.totalAmount)}</strong>
                  </div>
                  <div className="row-between small">
                    <span className="muted">{t('recycler.submittedAt')}</span>
                    <span>{formatDateTime(lot.handover.submittedAt)}</span>
                  </div>
                  {lot.handover.collectorConfirmedAt ? (
                    <div className="row-between small">
                      <span className="muted">{t('recycler.collectorConfirmedAt')}</span>
                      <span>{formatDateTime(lot.handover.collectorConfirmedAt)}</span>
                    </div>
                  ) : null}
                  {lot.handover.collectorRejectReason ? (
                    <div className="form-alert error">{lot.handover.collectorRejectReason}</div>
                  ) : null}
                </>
              ) : null}
              {completed ? (
                <Link className="btn btn-primary btn-sm" to="/recycler/lots">
                  <Receipt size={15} /> {t('recycler.recordPayment')}
                </Link>
              ) : null}
            </div>
          ) : (
            <form className="form" onSubmit={submit}>
              {formError ? <div className="form-alert error">{formError}</div> : null}

              <Field label={t('recycler.actualWeight')} hint={`${t('common.estimated')}: ${formatNumber(lot.estimatedWeightKg)} kg`}>
                <input
                  className="input"
                  type="number"
                  inputMode="decimal"
                  min="0.01"
                  step="0.01"
                  value={form.actualWeightKg}
                  onChange={(event) => setForm({ ...form, actualWeightKg: event.target.value })}
                  required
                  style={{ fontSize: '1.1rem', padding: 13 }}
                />
              </Field>

              <Field
                label={t('recycler.finalPrice')}
                hint={lot.expectedPricePerKg != null ? `${t('recycler.expectedPrice')}: ${formatMoney(lot.expectedPricePerKg)}` : undefined}
              >
                <input
                  className="input"
                  type="number"
                  inputMode="decimal"
                  min="0.01"
                  step="0.01"
                  value={form.finalPricePerKg}
                  onChange={(event) => setForm({ ...form, finalPricePerKg: event.target.value })}
                  required
                  style={{ fontSize: '1.1rem', padding: 13 }}
                />
              </Field>

              <Field label={t('recycler.paymentMode')}>
                <div className="row" style={{ gap: 8 }}>
                  {PAYMENT_MODES.map((mode) => (
                    <button
                      key={mode}
                      type="button"
                      className={`btn ${form.paymentMode === mode ? 'btn-primary' : 'btn-secondary'}`}
                      onClick={() => setForm({ ...form, paymentMode: mode })}
                    >
                      {t(`recycler.payment.${mode}`)}
                    </button>
                  ))}
                </div>
              </Field>

              <Field label={t('common.notesLabel', 'Note')} hint={t('common.optional')}>
                <input
                  className="input"
                  value={form.note}
                  onChange={(event) => setForm({ ...form, note: event.target.value })}
                  maxLength={300}
                />
              </Field>

              <div className="form-alert warn">
                <AlertTriangle size={16} />
                {t('recycler.twoSidedHint')}
              </div>

              <button type="submit" className="btn btn-primary btn-lg" disabled={busy}>
                <Receipt size={18} /> {t('recycler.confirmBtn')}
              </button>
            </form>
          )}
        </Card>

        <Card style={{ position: 'sticky', top: 84 }}>
          <div className="card-title">{t('matches.summary', 'Summary')}</div>
          <div className="stack-sm" style={{ marginTop: 12 }}>
            <div className="row-between small">
              <span className="muted">{t('common.weight')}</span>
              <strong className="nums">{formatNumber((lot.handover?.actualWeightKg ?? form.actualWeightKg) || 0)} kg</strong>
            </div>
            <div className="row-between small">
              <span className="muted">{t('common.pricePerKg')}</span>
              <strong className="nums">{formatMoney((lot.handover?.finalPricePerKg ?? form.finalPricePerKg) || 0)}</strong>
            </div>
            <div className="row-between small">
              <span className="muted">{t('recycler.paymentMode')}</span>
              <strong>{t(`recycler.payment.${lot.handover?.paymentMode ?? form.paymentMode}`)}</strong>
            </div>
            <hr className="divider" />
            <div className="row-between">
              <span className="small strong">{t('recycler.computedTotal')}</span>
              <strong className="nums" style={{ fontSize: '1.4rem', color: 'var(--green-800)' }}>
                {formatMoney(lot.handover?.totalAmount ?? total)}
              </strong>
            </div>
            <Badge tone="grey">
              <CheckCircle2 size={12} /> {t('lots.timeline')}
            </Badge>
          </div>
        </Card>
      </div>

      <ConfirmDialog
        open={confirmOpen}
        title={t('recycler.confirmTitle')}
        text={`${t('recycler.twoSidedHint')} ${t('common.total')}: ${formatMoney(total)}.`}
        confirmLabel={busy ? <Spinner light /> : t('recycler.confirmBtn')}
        onCancel={() => setConfirmOpen(false)}
        onConfirm={confirm}
        busy={busy}
      />
    </>
  );
}
