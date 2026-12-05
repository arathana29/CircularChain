import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  Check,
  Clock,
  ImageOff,
  MapPin,
  MessageSquare,
  Truck,
  X,
} from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { acceptLot, listIncoming, makeOffer, rejectLot } from '../../services/recycler.js';
import { useToast } from '../../context/ToastContext.jsx';
import {
  Badge,
  Card,
  ConfirmDialog,
  EmptyState,
  ErrorState,
  Field,
  LoadingBlock,
  Modal,
  PageHead,
  Spinner,
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';
import { formatDateTime, formatMoney, formatNumber, photoUrl, shortId } from '../../utils/format.js';

export default function IncomingLots() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { push } = useToast();
  const { data, loading, error, reload } = useFetch(() => listIncoming(), []);
  const [busyId, setBusyId] = useState(null);
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectReason, setRejectReason] = useState('');
  const [offerTarget, setOfferTarget] = useState(null);
  const [offerPrice, setOfferPrice] = useState('');
  const [offerNote, setOfferNote] = useState('');
  const [offerBusy, setOfferBusy] = useState(false);

  const accept = async (lot) => {
    setBusyId(lot.lotId);
    try {
      await acceptLot(lot.lotId);
      push(t('recycler.accept') + ' ✓');
      reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusyId(null);
    }
  };

  const reject = async () => {
    if (!rejectTarget) return;
    setBusyId(rejectTarget.lotId);
    try {
      await rejectLot(rejectTarget.lotId, rejectReason);
      push(t('recycler.reject'));
      setRejectTarget(null);
      setRejectReason('');
      reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusyId(null);
    }
  };

  const sendOffer = async (event) => {
    event.preventDefault();
    if (!offerTarget) return;
    setOfferBusy(true);
    try {
      await makeOffer(offerTarget.lotId, Number(offerPrice), offerNote || null);
      push(t('recycler.offerSent'));
      setOfferTarget(null);
      setOfferPrice('');
      setOfferNote('');
      reload();
    } catch (err) {
      push(err.message || t('recycler.offerError'), 'error');
    } finally {
      setOfferBusy(false);
    }
  };

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  const lots = data || [];

  return (
    <>
      <PageHead title={t('recycler.incomingTitle')} subtitle={t('recycler.incomingSub')} />

      {lots.length === 0 ? (
        <EmptyState icon={<Truck size={22} />} title={t('recycler.empty')} text={t('recycler.emptyText')} />
      ) : (
        <div className="stack">
          {lots.map((lot) => {
            const materialNames = lot.items
              ?.map((item) => t(`materials.${item.materialCode}`, item.materialName))
              .join(', ');
            const photo = photoUrl(lot.items?.[0]?.photoPath);
            return (
              <Card key={lot.lotId}>
                <div className="grid" style={{ gridTemplateColumns: '132px minmax(0, 1.5fr) minmax(0, 1fr)', gap: 18 }}>
                  <div
                    style={{
                      borderRadius: 12,
                      overflow: 'hidden',
                      background: 'var(--surface-2)',
                      aspectRatio: '1 / 1',
                      display: 'grid',
                      placeItems: 'center',
                    }}
                  >
                    {photo ? (
                      <img src={photo} alt="" style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                    ) : (
                      <span className="muted small center">
                        <ImageOff size={22} />
                        <div>{t('lots.noPhoto')}</div>
                      </span>
                    )}
                  </div>

                  <div className="stack-sm">
                    <div className="row" style={{ gap: 8 }}>
                      <span className="card-title">
                        {shortId(lot.lotId)} · {materialNames}
                      </span>
                      <StatusBadge status={lot.status} />
                    </div>
                    <div className="row small muted" style={{ gap: 12 }}>
                      <span className="nums">{formatNumber(lot.estimatedWeightKg)} kg</span>
                      <span className="row" style={{ gap: 4 }}>
                        <MapPin size={14} /> {lot.city || '—'}
                        {lot.distanceKm != null ? ` · ${formatNumber(lot.distanceKm, 1)} km` : ''}
                      </span>
                    </div>
                    <div className="small">
                      <span className="muted">{t('recycler.collector')}: </span>
                      <strong>{lot.collectorName}</strong>
                      {lot.collectorPhone ? <span className="muted"> · {lot.collectorPhone}</span> : null}
                    </div>
                    <div className="row small muted" style={{ gap: 10 }}>
                      <Clock size={14} /> {formatDateTime(lot.createdAt)}
                    </div>
                    {lot.items?.some((item) => item.hazardous) ? (
                      <Badge tone="amber">⚠ {t('safety.hazardBadge')}</Badge>
                    ) : null}
                    {lot.address ? <span className="small muted">{lot.address}</span> : null}
                  </div>

                  <div className="stack-sm">
                    <div className="row-between small">
                      <span className="muted">{t('recycler.expectedPrice')}</span>
                      <strong className="nums">
                        {lot.expectedPricePerKg != null ? `${formatMoney(lot.expectedPricePerKg)}/kg` : '—'}
                      </strong>
                    </div>
                    <div className="row-between small">
                      <span className="muted">{t('recycler.estimatedValue')}</span>
                      <strong className="nums">{formatMoney(lot.estimatedValue)}</strong>
                    </div>
                    {lot.myOffer ? (
                      <div className="row-between small">
                        <span className="muted">{t('recycler.offer')}</span>
                        <span className="nums">
                          {formatMoney(lot.myOffer.pricePerKg)}/kg <StatusBadge status={lot.myOffer.status} />
                        </span>
                      </div>
                    ) : null}

                    <div className="row" style={{ gap: 8, marginTop: 6 }}>
                      {lot.status === 'MATCHED' ? (
                        <>
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            disabled={busyId === lot.lotId}
                            onClick={() => accept(lot)}
                          >
                            {busyId === lot.lotId ? <Spinner light /> : <Check size={15} />} {t('recycler.accept')}
                          </button>
                          <button
                            type="button"
                            className="btn btn-danger btn-sm"
                            disabled={busyId === lot.lotId}
                            onClick={() => setRejectTarget(lot)}
                          >
                            <X size={15} /> {t('recycler.reject')}
                          </button>
                        </>
                      ) : null}
                      {lot.status === 'HANDED_OVER' ? (
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          onClick={() => navigate(`/recycler/lots/${lot.lotId}/confirm`)}
                        >
                          <Check size={15} /> {t('recycler.viewConfirm')}
                        </button>
                      ) : null}
                      {['MATCHED', 'HANDED_OVER'].includes(lot.status) ? (
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => {
                            setOfferTarget(lot);
                            setOfferPrice(lot.expectedPricePerKg ?? '');
                          }}
                        >
                          <MessageSquare size={15} /> {t('recycler.offer')}
                        </button>
                      ) : null}
                      {lot.status === 'COMPLETED' ? (
                        <Badge tone="green">{t('status.COMPLETED')}</Badge>
                      ) : null}
                    </div>
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      )}

      <Modal
        open={Boolean(offerTarget)}
        onClose={() => setOfferTarget(null)}
        title={t('recycler.offerTitle')}
      >
        <form className="form" onSubmit={sendOffer}>
          <div className="small muted">
            {shortId(offerTarget?.lotId)} · {formatNumber(offerTarget?.estimatedWeightKg)} kg ·{' '}
            {offerTarget?.collectorName}
          </div>
          <Field label={`${t('recycler.offerPrice')} (₹)`} hint={`${t('recycler.expectedPrice')}: ${formatMoney(offerTarget?.expectedPricePerKg)}/kg`}>
            <input
              className="input"
              type="number"
              min="0.01"
              step="0.01"
              value={offerPrice}
              onChange={(event) => setOfferPrice(event.target.value)}
              required
            />
          </Field>
          <Field label={t('recycler.offerNote')}>
            <textarea
              className="textarea"
              value={offerNote}
              onChange={(event) => setOfferNote(event.target.value)}
              maxLength={500}
            />
          </Field>
          <div className="modal-actions">
            <button type="button" className="btn btn-secondary" onClick={() => setOfferTarget(null)}>
              {t('common.cancel')}
            </button>
            <button type="submit" className="btn btn-primary" disabled={offerBusy}>
              {offerBusy ? <Spinner light /> : null} {t('recycler.offer')}
            </button>
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(rejectTarget)}
        onClose={() => setRejectTarget(null)}
        title={t('recycler.rejectTitle')}
      >
        <div className="form">
          <p className="small muted">
            {shortId(rejectTarget?.lotId)} · {rejectTarget?.collectorName}
          </p>
          <Field label={t('recycler.rejectReason')}>
            <input
              className="input"
              value={rejectReason}
              onChange={(event) => setRejectReason(event.target.value)}
              maxLength={300}
            />
          </Field>
          <div className="modal-actions">
            <button type="button" className="btn btn-secondary" onClick={() => setRejectTarget(null)}>
              {t('common.cancel')}
            </button>
            <button type="button" className="btn btn-danger" onClick={reject} disabled={busyId === rejectTarget?.lotId}>
              {busyId === rejectTarget?.lotId ? <Spinner light /> : null} {t('recycler.rejectConfirm')}
            </button>
          </div>
        </div>
      </Modal>
    </>
  );
}
