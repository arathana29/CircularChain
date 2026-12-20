import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  Check,
  Clock,
  ImageOff,
  MapPin,
  MessageSquare,
  RotateCcw,
  Search,
  Truck,
  X,
} from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { acceptLot, listIncoming, makeOffer, recordPayment, rejectLot } from '../../services/recycler.js';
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
import { emptyIncomingFilters, filterAndSortIncomingLots } from '../../utils/incomingLots.js';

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
  const [payTarget, setPayTarget] = useState(null);
  const [payForm, setPayForm] = useState({ mode: 'UPI', status: 'PAID', reference: '' });
  const [payBusy, setPayBusy] = useState(false);
  const [filters, setFilters] = useState(emptyIncomingFilters);

  const allLots = data || [];
  const lots = useMemo(() => filterAndSortIncomingLots(allLots, filters), [allLots, filters]);
  const materialOptions = useMemo(() => {
    const seen = new Map();
    allLots.forEach((lot) => {
      (lot.items || []).forEach((item) => {
        if (item.materialCode && !seen.has(item.materialCode)) {
          seen.set(item.materialCode, item.materialName || item.materialCode);
        }
      });
    });
    return [...seen.entries()].map(([code, name]) => ({ code, name }));
  }, [allLots]);
  const cityOptions = useMemo(
    () => [...new Set(allLots.map((lot) => lot.city).filter(Boolean))].sort(),
    [allLots]
  );
  const filtersActive = JSON.stringify(filters) !== JSON.stringify(emptyIncomingFilters);

  const updateFilter = (key) => (event) =>
    setFilters((current) => ({ ...current, [key]: event.target.value }));

  const submitPayment = async (event) => {
    event.preventDefault();
    if (!payTarget?.handover?.id) return;
    setPayBusy(true);
    try {
      await recordPayment(payTarget.handover.id, {
        mode: payForm.mode,
        status: payForm.status,
        reference: payForm.reference || null,
      });
      push(t('handover.paymentRecorded'));
      setPayTarget(null);
      setPayForm({ mode: 'UPI', status: 'PAID', reference: '' });
      reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setPayBusy(false);
    }
  };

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

  return (
    <>
      <PageHead title={t('recycler.incomingTitle')} subtitle={t('recycler.incomingSub')} />

      {allLots.length === 0 ? (
        <EmptyState icon={<Truck size={22} />} title={t('recycler.empty')} text={t('recycler.emptyText')} />
      ) : (
        <>
          <div
            style={{
              background: 'var(--surface)',
              border: '1px solid var(--border)',
              borderRadius: 'var(--radius-lg)',
              padding: 20,
              boxShadow: 'var(--shadow-sm)',
              marginBottom: 18,
            }}
          >
            <div
              style={{
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))',
                gap: 12,
              }}
            >
              <Field label={t('common.search')}>
                <input
                  className="input"
                  type="search"
                  value={filters.query}
                  onChange={updateFilter('query')}
                  placeholder={t('recycler.searchPlaceholder')}
                  aria-label={t('recycler.searchPlaceholder')}
                />
              </Field>
              <Field label={t('recycler.materialFilter')}>
                <select
                  className="select"
                  aria-label={t('recycler.materialFilter')}
                  value={filters.material}
                  onChange={updateFilter('material')}
                >
                  <option value="">{t('common.all')}</option>
                  {materialOptions.map((item) => (
                    <option key={item.code} value={item.code}>
                      {t(`materials.${item.code}`, item.name)}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label={t('common.status')}>
                <select
                  className="select"
                  aria-label={t('common.status')}
                  value={filters.status}
                  onChange={updateFilter('status')}
                >
                  <option value="">{t('common.all')}</option>
                  {['MATCHED', 'HANDED_OVER', 'PENDING_CONFIRMATION', 'COMPLETED'].map((status) => (
                    <option key={status} value={status}>
                      {t(`status.${status}`, status)}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label={t('common.city')}>
                <select
                  className="select"
                  aria-label={t('common.city')}
                  value={filters.city}
                  onChange={updateFilter('city')}
                >
                  <option value="">{t('common.all')}</option>
                  {cityOptions.map((city) => (
                    <option key={city} value={city}>{city}</option>
                  ))}
                </select>
              </Field>
              <Field label={t('recycler.offerStatus')}>
                <select
                  className="select"
                  aria-label={t('recycler.offerStatus')}
                  value={filters.offerStatus}
                  onChange={updateFilter('offerStatus')}
                >
                  <option value="">{t('common.all')}</option>
                  <option value="NONE">{t('recycler.offerNone')}</option>
                  {['PENDING', 'ACCEPTED', 'REJECTED'].map((status) => (
                    <option key={status} value={status}>
                      {t(`status.${status}`, status)}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label={t('recycler.minWeight')}>
                <input
                  className="input"
                  type="number"
                  min="0"
                  step="0.1"
                  aria-label={t('recycler.minWeight')}
                  value={filters.minWeight}
                  onChange={updateFilter('minWeight')}
                />
              </Field>
              <Field label={t('recycler.maxWeight')}>
                <input
                  className="input"
                  type="number"
                  min="0"
                  step="0.1"
                  aria-label={t('recycler.maxWeight')}
                  value={filters.maxWeight}
                  onChange={updateFilter('maxWeight')}
                />
              </Field>
              <Field label={t('recycler.sortBy')}>
                <select
                  className="select"
                  aria-label={t('recycler.sortBy')}
                  value={filters.sort}
                  onChange={updateFilter('sort')}
                >
                  <option value="newest">{t('recycler.sortNewest')}</option>
                  <option value="oldest">{t('recycler.sortOldest')}</option>
                  <option value="price_desc">{t('recycler.sortPriceDesc')}</option>
                  <option value="value_desc">{t('recycler.sortValueDesc')}</option>
                  <option value="weight_desc">{t('recycler.sortWeightDesc')}</option>
                  <option value="weight_asc">{t('recycler.sortWeightAsc')}</option>
                </select>
              </Field>
            </div>
            <div className="row-between" style={{ marginTop: 12, gap: 10, flexWrap: 'wrap' }}>
              <span className="small muted">
                {t('recycler.showing', { count: lots.length, total: allLots.length })}
              </span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setFilters({ ...emptyIncomingFilters })}
                disabled={!filtersActive}
              >
                <RotateCcw size={14} /> {t('recycler.clearFilters')}
              </button>
            </div>
          </div>

          {lots.length === 0 ? (
            <EmptyState
              icon={<Search size={22} />}
              title={t('recycler.noFilterMatch')}
              text={t('recycler.noFilterMatchText')}
              action={
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  onClick={() => setFilters({ ...emptyIncomingFilters })}
                >
                  {t('recycler.clearFilters')}
                </button>
              }
            />
          ) : (
        <div className="stack">
          {lots.map((lot) => {
            const materialNames = lot.items
              ?.map((item) => t(`materials.${item.materialCode}`, item.materialName))
              .join(', ');
            const photo = photoUrl(lot.items?.[0]?.photoPath);
            return (
              <Card key={lot.lotId}>
                <div className="lot-row">
                  <div className="photo-frame">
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
                    {(lot.items || [])
                      .filter((item) => item.verified
                        && item.predictedLabel === item.materialCode
                        && item.predictedConfidence != null)
                      .map((item) => (
                        <span key={item.id} className="tiny muted">
                          {t('ai.confirmed')}
                        </span>
                      ))}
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
                        lot.handover?.payment ? (
                          <Badge tone={lot.handover.payment.status === 'PAID' ? 'green' : 'amber'}>
                            {t('handover.paymentStatus')}: {t(`status.${lot.handover.payment.status}`, lot.handover.payment.status)}
                          </Badge>
                        ) : (
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => setPayTarget(lot)}
                          >
                            {t('recycler.recordPayment')}
                          </button>
                        )
                      ) : null}
                      {lot.status === 'PENDING_CONFIRMATION' ? (
                        <Badge tone="amber" className="badge-wrap">{t('recycler.waitingCollector')}</Badge>
                      ) : null}
                    </div>
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
          )}
        </>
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
        open={Boolean(payTarget)}
        onClose={() => setPayTarget(null)}
        title={t('recycler.recordPayment')}
      >
        <form className="form" onSubmit={submitPayment}>
          <div className="small muted">
            {shortId(payTarget?.lotId)} · {payTarget?.collectorName} ·{' '}
            {formatMoney(payTarget?.handover?.totalAmount)}
          </div>
          <Field label={t('recycler.paymentMode')}>
            <select
              className="select"
              value={payForm.mode}
              onChange={(event) => setPayForm({ ...payForm, mode: event.target.value })}
            >
              {['CASH', 'UPI', 'BANK_TRANSFER'].map((mode) => (
                <option key={mode} value={mode}>{t(`recycler.payment.${mode}`)}</option>
              ))}
            </select>
          </Field>
          <Field label={t('handover.paymentStatus')}>
            <select
              className="select"
              value={payForm.status}
              onChange={(event) => setPayForm({ ...payForm, status: event.target.value })}
            >
              {['PAID', 'PENDING', 'FAILED', 'DISPUTED'].map((status) => (
                <option key={status} value={status}>{t(`status.${status}`, status)}</option>
              ))}
            </select>
          </Field>
          <Field label={t('handover.paymentReference')} hint={t('common.optional')}>
            <input
              className="input"
              value={payForm.reference}
              maxLength={120}
              onChange={(event) => setPayForm({ ...payForm, reference: event.target.value })}
              placeholder={t('recycler.paymentReferencePlaceholder')}
            />
          </Field>
          <div className="form-alert warn">{t('handover.paymentDisclaimer')}</div>
          <div className="modal-actions">
            <button type="button" className="btn btn-secondary" onClick={() => setPayTarget(null)}>
              {t('common.cancel')}
            </button>
            <button type="submit" className="btn btn-primary" disabled={payBusy}>
              {payBusy ? <Spinner light /> : null} {t('common.save')}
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
