import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ArrowLeft,
  CloudOff,
  ImageOff,
  Lock,
  MapPin,
  Pencil,
  RefreshCw,
  Search,
  Truck,
} from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import {
  cancelSelection,
  confirmHandover,
  confirmPayment,
  correctMaterial,
  getLot,
  getLotAi,
  rejectHandover,
  retryPrediction,
  verifyMaterial,
} from '../../services/lots.js';
import { getPriceEstimate, getPriceStats } from '../../services/prices.js';
import { listMaterials } from '../../services/materials.js';
import { db } from '../../utils/db.js';
import { useToast } from '../../context/ToastContext.jsx';
import {
  Badge,
  Card,
  ConfirmDialog,
  EmptyState,
  ErrorState,
  LoadingBlock,
  PageHead,
  Spinner,
  Stat,
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';
import AiSuggestion from '../../components/AiSuggestion.jsx';
import { formatDateTime, formatMoney, formatNumber, photoUrl, shortId } from '../../utils/format.js';
import {
  localizeJourneyNote,
  localizePriceEstimate,
  localizePriceStatsMessage,
} from '../../utils/serverText.js';
import { summarizeLotEditChanges } from '../../utils/lotEdit.js';

export default function LotDetails() {
  const { t } = useTranslation();
  const { id } = useParams();

  if (id.startsWith('local-')) {
    return <LocalLot uuid={id.replace('local-', '')} />;
  }
  return <RemoteLot id={id} />;
}

function LocalLot({ uuid }) {
  const { t } = useTranslation();
  const [lot, setLot] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    db.pendingLots
      .get(uuid)
      .then((row) => setLot(row || null))
      .finally(() => setLoading(false));
  }, [uuid]);

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (!lot) {
    return (
      <EmptyState
        title={t('lots.notFound')}
        text={t('lots.pendingSync')}
        action={<Link className="btn btn-primary" to="/collector/lots">{t('nav.myLots')}</Link>}
      />
    );
  }

  return (
    <>
      <Link to="/collector/lots" className="row small" style={{ gap: 6, marginBottom: 14 }}>
        <ArrowLeft size={15} /> {t('nav.myLots')}
      </Link>
      <PageHead
        title={`${t('lots.lot')} ${t('common.savedOnPhone')}`}
        subtitle={t('lots.pendingSync')}
        actions={<Badge tone="amber"><CloudOff size={12} /> {t('common.savedOnPhone')}</Badge>}
      />

      <Card>
        <div className="grid grid-3">
          <div>
            <div className="small muted">{t('common.weight')}</div>
            <div className="strong nums">{formatNumber(lot.estimatedWeightKg)} kg</div>
          </div>
          <div>
            <div className="small muted">{t('lots.location')}</div>
            <div className="strong">{lot.city || lot.address || '—'}</div>
          </div>
          <div>
            <div className="small muted">{t('common.date')}</div>
            <div className="strong">{formatDateTime(lot.createdAt)}</div>
          </div>
        </div>
        {lot.notes ? <p className="small muted" style={{ marginTop: 14 }}>{lot.notes}</p> : null}
        {lot.lastError ? (
          <div className="form-alert warn" style={{ marginTop: 14 }}>
            <RefreshCw size={16} /> {lot.lastError}
          </div>
        ) : null}
      </Card>
    </>
  );
}

function RemoteLot({ id }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { push } = useToast();
  const { data: lot, loading, error, reload } = useFetch(() => getLot(id), [id]);
  const { data: aiData, reload: reloadAi } = useFetch(() => getLotAi(id), [id]);
  const { data: materials } = useFetch(() => listMaterials(), []);
  const [estimate, setEstimate] = useState(null);
  const [estimateMeta, setEstimateMeta] = useState(null);
  const [correctingItemId, setCorrectingItemId] = useState(null);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [rejectOpen, setRejectOpen] = useState(false);
  const [rejectReason, setRejectReason] = useState('');
  const [acceptDeviation, setAcceptDeviation] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!lot?.items?.length) return;
    let cancelled = false;
    getPriceStats(lot.items[0].materialId, { city: lot.city })
      .then((stats) => {
        if (!cancelled) setEstimate(stats);
      })
      .catch(() => {});
    getPriceEstimate(lot.items[0].materialId, {
      city: lot.city,
      weightKg: lot.estimatedWeightKg,
    })
      .then((meta) => {
        if (!cancelled) setEstimateMeta(meta);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [lot?.items, lot?.city, lot?.estimatedWeightKg]);

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) {
    return (
      <EmptyState
        title={t('lots.notFound')}
        text={t('lots.notFoundText')}
        action={<Link className="btn btn-primary" to="/collector/lots">{t('nav.myLots')}</Link>}
      />
    );
  }
  if (!lot) return null;

  const confirmFinal = async (acceptDeviation) => {
    setBusy(true);
    try {
      await confirmHandover(lot.id, acceptDeviation);
      push(t('handover.confirmed'));
      reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const rejectFinal = async () => {
    setBusy(true);
    try {
      await rejectHandover(lot.id, rejectReason || null);
      push(t('handover.rejected'), 'warn');
      setRejectOpen(false);
      reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const confirmReceivedPayment = async () => {
    setBusy(true);
    try {
      await confirmPayment(lot.id);
      push(t('handover.paymentConfirmed'));
      reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const verifyItem = async (itemId) => {
    try {
      await verifyMaterial(lot.id, itemId);
      push(t('ai.confirmed'));
      reload();
      reloadAi();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    }
  };

  const correctItem = async (itemId, materialId) => {
    if (!materialId) return;
    try {
      await correctMaterial(lot.id, itemId, Number(materialId));
      push(t('ai.corrected'));
      setCorrectingItemId(null);
      reload();
      reloadAi();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    }
  };

  const retryAi = async (itemId) => {
    try {
      await retryPrediction(lot.id, itemId);
      reloadAi();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    }
  };

  const changeRecycler = async () => {
    setBusy(true);
    try {
      await cancelSelection(lot.id);
      push(t('common.save'));
      setConfirmOpen(false);
      navigate(`/collector/matches/${lot.id}`);
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const photo = photoUrl(lot.photoPath || lot.items?.[0]?.photoPath);

  return (
    <>
      <Link to="/collector/lots" className="row small" style={{ gap: 6, marginBottom: 14 }}>
        <ArrowLeft size={15} /> {t('nav.myLots')}
      </Link>

      <PageHead
        title={`${t('lots.lot')} ${shortId(lot.id)}`}
        subtitle={`${formatDateTime(lot.createdAt)} · ${lot.city || '—'}`}
        actions={
          <>
            <StatusBadge status={lot.status} />
            {lot.editable ? (
              <Link className="btn btn-secondary btn-sm" to={`/collector/lots/${lot.id}/edit`}>
                <Pencil size={15} /> {t('lots.editAction')}
              </Link>
            ) : null}
            {['SYNCED', 'MATCHED', 'REJECTED'].includes(lot.status) ? (
              <Link className="btn btn-primary btn-sm" to={`/collector/matches/${lot.id}`}>
                <Search size={15} /> {t('collector.matchAction')}
              </Link>
            ) : null}
          </>
        }
      />

      {!lot.editable ? (
        <div className="form-alert" style={{ marginBottom: 16 }}>
          <Lock size={16} />
          <div className="small">
            <strong>{t('lots.editBlocked')}</strong> {t('lots.editBlockedHint')}
          </div>
        </div>
      ) : null}

      <div className="split">
        <div className="stack">
          <Card>
            <div className="photo-split">
              <div className="photo-frame">
                {photo ? (
                  <img src={photo} alt={t('lots.photo')} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                ) : (
                  <div className="center muted small">
                    <ImageOff size={24} style={{ margin: '0 auto 6px' }} />
                    {t('lots.noPhoto')}
                  </div>
                )}
              </div>

              <div className="stack-sm">
                {lot.items?.map((item) => (
                  <div key={item.id} className="row" style={{ gap: 10 }}>
                    <span className="tile-icon" style={{ width: 36, height: 36 }}>
                      <MaterialIcon code={item.materialCode} size={18} />
                    </span>
                    <div className="grow">
                      <div className="strong">{t(`materials.${item.materialCode}`, item.materialName)}</div>
                      <div className="small muted nums">
                        {formatNumber(item.estimatedWeightKg)} kg
                        {item.hazardous ? (
                          <Badge tone="amber" className="nowrap" style={{ marginLeft: 8 }}>
                            {t('safety.hazardBadge')}
                          </Badge>
                        ) : null}
                        {item.verified && aiData?.items?.find((row) => row.itemId === item.id)?.suggestedMaterialCode === item.materialCode ? (
                          <Badge tone="blue" className="nowrap" style={{ marginLeft: 8 }}>
                            {t('ai.confirmed')}
                          </Badge>
                        ) : null}
                      </div>

                      {(() => {
                        const suggestion = aiData?.items?.find((row) => row.itemId === item.id);
                        if (!suggestion) return null;
                        if (!item.verified && suggestion.suggestedMaterialCode) {
                          return (
                            <div style={{ marginTop: 8 }}>
                              <AiSuggestion
                                compact
                                result={{
                                  available: aiData.available,
                                  status: suggestion.status,
                                  materialId: suggestion.suggestedMaterialId,
                                  materialCode: suggestion.suggestedMaterialCode,
                                  materialName: suggestion.suggestedMaterialName,
                                  confidence: suggestion.confidence,
                                  modelVersion: suggestion.modelVersion,
                                }}
                                onConfirm={() => verifyItem(item.id)}
                                onCorrect={() => setCorrectingItemId(item.id)}
                                onRetry={() => retryAi(item.id)}
                              />
                            </div>
                          );
                        }
                        if (!item.verified && suggestion.status === 'NEEDS_REVIEW') {
                          return (
                            <div style={{ marginTop: 8 }}>
                              <span className="tiny muted">{t('ai.uncertain')}</span>
                              <button type="button" className="btn btn-ghost btn-sm" onClick={() => retryAi(item.id)}>
                                <RefreshCw size={13} /> {t('ai.retry')}
                              </button>
                            </div>
                          );
                        }
                        if (!item.verified) {
                          // No stored suggestion yet: inference failed, was
                          // disabled, or has not run. Offer an explicit retry.
                          return (
                            <div className="row" style={{ marginTop: 8, gap: 8 }}>
                              <span className="tiny muted">
                                {aiData.available ? t('ai.noSuggestion') : t('ai.unavailable')}
                              </span>
                              {aiData.available ? (
                                <button type="button" className="btn btn-ghost btn-sm" onClick={() => retryAi(item.id)}>
                                  <RefreshCw size={13} /> {t('ai.retry')}
                                </button>
                              ) : null}
                            </div>
                          );
                        }
                        return null;
                      })()}

                      {correctingItemId === item.id ? (
                        <div className="field" style={{ marginTop: 8, maxWidth: 260 }}>
                          <label htmlFor={`correct-${item.id}`}>{t('ai.chooseMaterial')}</label>
                          <select
                            id={`correct-${item.id}`}
                            className="select"
                            defaultValue=""
                            onChange={(event) => correctItem(item.id, event.target.value)}
                          >
                            <option value="" disabled>{t('ai.chooseMaterial')}</option>
                            {(materials || []).map((material) => (
                              <option key={material.id} value={material.id}>
                                {t(`materials.${material.code}`, material.name)}
                              </option>
                            ))}
                          </select>
                        </div>
                      ) : null}
                    </div>
                  </div>
                ))}
                <hr className="divider" />
                <div className="row small" style={{ gap: 6 }}>
                  <MapPin size={15} className="muted" />
                  {lot.address || lot.city || t('common.notAvailable')}
                </div>
                {lot.notes ? <p className="small muted">{lot.notes}</p> : null}
              </div>
            </div>
          </Card>

          <Card>
            <div className="card-head">
              <div className="card-title">{t('lots.timeline')}</div>
              <Badge tone="grey">{lot.journey?.length || 0}</Badge>
            </div>
            {lot.journey?.length ? (
              <ul className="timeline">
                {lot.journey.map((event, index) => (
                  <li key={event.id}>
                    <span className={`timeline-dot ${index === lot.journey.length - 1 ? 'done' : ''}`}>
                      <span className="dot" />
                    </span>
                    <div className="timeline-body">
                      <div className="timeline-title">
                        {t(`status.${event.status}`, event.status)} — {localizeJourneyNote(t, event.note)}
                      </div>
                      <div className="timeline-meta">
                        {formatDateTime(event.createdAt)}
                        {event.actorRole ? ` · ${event.actorRole.toLowerCase()}` : ''}
                      </div>
                    </div>
                  </li>
                ))}
              </ul>
            ) : (
              <span className="small muted">{t('common.noData')}</span>
            )}
          </Card>

          {lot.editHistory?.length ? (
            <Card>
              <div className="card-head">
                <div className="card-title">{t('lots.editHistory')}</div>
                <Badge tone="grey">{lot.editHistory.length}</Badge>
              </div>
              <div className="list">
                {lot.editHistory.map((entry) => {
                  const changes = summarizeLotEditChanges(t, entry.before, entry.after);
                  return (
                    <div className="list-row" key={entry.id} style={{ alignItems: 'flex-start' }}>
                      <div className="list-main">
                        <div className="list-title small">
                          {t('lots.editHistoryBy', {
                            actor: t(`auth.${String(entry.actorRole || 'collector').toLowerCase()}`, entry.actorRole || 'COLLECTOR'),
                          })}
                        </div>
                        <div className="list-sub">{formatDateTime(entry.createdAt)}</div>
                        {entry.reason ? <div className="tiny muted">{entry.reason}</div> : null}
                        <div className="stack-sm" style={{ marginTop: 6 }}>
                          {changes.map((line, index) => (
                            <div className="small" key={index}>{line}</div>
                          ))}
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            </Card>
          ) : null}

          {lot.offers?.length ? (
            <Card>
              <div className="card-title" style={{ marginBottom: 10 }}>
                {t('lots.offers')}
              </div>
              <div className="list">
                {lot.offers.map((offer) => (
                  <div className="list-row" key={offer.id}>
                    <div className="list-main">
                      <div className="list-title">{offer.recyclerName}</div>
                      <div className="list-sub">{formatDateTime(offer.createdAt)}</div>
                    </div>
                    <strong className="nums">{formatMoney(offer.pricePerKg)}/kg</strong>
                    <StatusBadge status={offer.status} />
                  </div>
                ))}
              </div>
            </Card>
          ) : null}
        </div>

        <div className="stack">
          <Card>
            <div className="card-title">{t('lots.priceEstimate')}</div>
            {estimate ? (
              estimate.available ? (
                <div className="stack-sm" style={{ marginTop: 10 }}>
                  <div className="row-between">
                    <span className="small muted">{t('price.range')}</span>
                    <Badge tone={estimate.reliable ? 'green' : 'amber'}>
                      {estimate.reliable ? t('price.reliable') : t('price.indicative')}
                    </Badge>
                  </div>
                  <div className="nums strong" style={{ fontSize: '1.2rem' }}>
                    {formatMoney(estimate.lowerPrice)} – {formatMoney(estimate.upperPrice)}
                  </div>
                  <div className="small muted">
                    {t('price.midpoint')}: <strong>{formatMoney(estimate.midpoint)}</strong>
                  </div>
                  {estimateMeta ? (
                    <div className="stack-sm" style={{ marginTop: 4 }}>
                      <div className="row" style={{ gap: 6, flexWrap: 'wrap' }}>
                        <Badge tone={estimateMeta.sourceType === 'VERIFIED_TRANSACTIONS' ? 'green' : 'blue'}>
                          {estimateMeta.sourceType === 'VERIFIED_TRANSACTIONS'
                            ? t('price.verifiedTransactions')
                            : estimateMeta.sourceType === 'SOURCED_MARKET'
                              ? t('price.sourcedMarket')
                              : t('price.insufficient')}
                        </Badge>
                        {estimateMeta.confidence ? (
                          <Badge tone="grey">{t('price.confidence')}: {estimateMeta.confidence}</Badge>
                        ) : null}
                      </div>
                      <span className="tiny muted">
                        {localizePriceEstimate(t, estimateMeta, lot.items?.[0]?.materialCode)}
                      </span>
                      <span className="tiny muted">{t('price.neverFinal')}</span>
                    </div>
                  ) : null}
                  <Link className="btn btn-secondary btn-sm" to="/collector/prices">
                    {t('price.title')}
                  </Link>
                </div>
              ) : (
                <div className="stack-sm" style={{ marginTop: 10 }}>
                  <span className="badge badge-amber">{t('price.unavailable')}</span>
                  <span className="small muted">
                    {localizePriceStatsMessage(
                      t,
                      estimate,
                      lot.items?.[0]?.materialCode || lot.items?.[0]?.materialName
                    )}
                  </span>
                </div>
              )
            ) : (
              <div className="skeleton" style={{ height: 60, marginTop: 10 }} />
            )}
          </Card>

          {lot.selectedRecycler ? (
            <Card>
              <div className="card-title">{t('lots.recycler')}</div>
              <div className="stack-sm" style={{ marginTop: 10 }}>
                <div className="row" style={{ gap: 10 }}>
                  <span className="list-thumb">
                    <Truck size={19} />
                  </span>
                  <div>
                    <div className="strong">{lot.selectedRecycler.name}</div>
                    <div className="small muted">
                      {lot.selectedRecycler.city} · {lot.selectedRecycler.authorizationNo}
                    </div>
                  </div>
                </div>
                <div className="row-between small">
                  <span className="muted">{t('common.reliability')}</span>
                  <strong>{formatNumber(lot.selectedRecycler.reliability * 100, 0)}%</strong>
                </div>
                <a className="btn btn-secondary btn-sm" href={`tel:${lot.selectedRecycler.phone}`}>
                  {lot.selectedRecycler.phone}
                </a>
                {lot.status === 'MATCHED' ? (
                  <button type="button" className="btn btn-ghost btn-sm" onClick={() => setConfirmOpen(true)}>
                    {t('matches.select')} — {t('matches.change')}
                  </button>
                ) : null}
              </div>
            </Card>
          ) : null}

          {lot.handover ? (
            <Card>
              <div className="card-head">
                <div className="card-title">{t('lots.handover')}</div>
                <StatusBadge status={lot.handover.status} />
              </div>
              <div className="stack-sm" style={{ marginTop: 10 }}>
                <Stat
                  label={t('matches.netReturn')}
                  value={formatMoney(lot.handover.totalAmount)}
                  note={`${formatNumber(lot.handover.actualWeightKg)} kg × ${formatMoney(lot.handover.finalPricePerKg)}`}
                  accent
                />
                <div className="row-between small">
                  <span className="muted">{t('lots.paymentMode')}</span>
                  <strong>{t(`recycler.payment.${lot.handover.paymentMode}`)}</strong>
                </div>
                <div className="row-between small">
                  <span className="muted">{t('handover.submittedAt')}</span>
                  <strong>{formatDateTime(lot.handover.submittedAt)}</strong>
                </div>
                {lot.handover.priceDeviationPercent != null
                && Math.abs(Number(lot.handover.priceDeviationPercent)) > 10 ? (
                  <div className="form-alert warn">
                    {t('handover.deviation', {
                      percent: formatNumber(Math.abs(lot.handover.priceDeviationPercent), 1),
                    })}
                  </div>
                ) : null}

                {lot.handover.status === 'PENDING_CONFIRMATION' ? (
                  <>
                    <p className="small muted">{t('handover.pleaseCheck')}</p>
                    {Math.abs(Number(lot.handover.priceDeviationPercent || 0)) > 10 ? (
                      <label className="row small" style={{ gap: 8, alignItems: 'flex-start' }}>
                        <input
                          type="checkbox"
                          checked={acceptDeviation}
                          onChange={(event) => setAcceptDeviation(event.target.checked)}
                        />
                        <span>{t('handover.acceptDeviation')}</span>
                      </label>
                    ) : null}
                    <button
                      type="button"
                      className="btn btn-primary"
                      disabled={busy || (Math.abs(Number(lot.handover.priceDeviationPercent || 0)) > 10 && !acceptDeviation)}
                      onClick={() => confirmFinal(acceptDeviation)}
                    >
                      {busy ? <Spinner light /> : null} {t('handover.confirmWeightPrice')}
                    </button>
                    <button type="button" className="btn btn-danger btn-sm" disabled={busy} onClick={() => setRejectOpen(true)}>
                      {t('handover.reject')}
                    </button>
                  </>
                ) : null}

                {lot.handover.status === 'COMPLETED' ? (
                  <>
                    <div className="row-between small">
                      <span className="muted">{t('lots.confirmedAt')}</span>
                      <strong>{formatDateTime(lot.handover.collectorConfirmedAt || lot.handover.confirmedAt)}</strong>
                    </div>
                    {lot.handover.payment ? (
                      <div className="stack-sm">
                        <div className="row-between small">
                          <span className="muted">{t('handover.paymentStatus')}</span>
                          <StatusBadge status={lot.handover.payment.status} />
                        </div>
                        {lot.handover.payment.status === 'PAID' && !lot.handover.payment.collectorConfirmedAt ? (
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            disabled={busy}
                            onClick={confirmReceivedPayment}
                          >
                            {t('handover.confirmReceived')}
                          </button>
                        ) : null}
                        {lot.handover.payment.collectorConfirmedAt ? (
                          <Badge tone="green">{t('handover.received')}</Badge>
                        ) : null}
                      </div>
                    ) : (
                      <span className="small muted">{t('handover.noPayment')}</span>
                    )}
                  </>
                ) : null}

                {lot.handover.status === 'DISPUTED' ? (
                  <div className="form-alert error">
                    {lot.handover.collectorRejectReason || t('handover.disputed')}
                  </div>
                ) : null}
              </div>
            </Card>
          ) : null}
        </div>
      </div>

      <ConfirmDialog
        open={rejectOpen}
        title={t('handover.reject')}
        text={t('handover.rejectHint')}
        confirmLabel={busy ? <Spinner light /> : t('handover.reject')}
        onCancel={() => setRejectOpen(false)}
        onConfirm={rejectFinal}
        busy={busy}
        danger
      />

      <ConfirmDialog
        open={confirmOpen}
        title={t('matches.select')}
        text={t('matches.confirmText', { name: lot.selectedRecycler?.name || '' })}
        confirmLabel={busy ? <Spinner light /> : t('common.confirm')}
        onCancel={() => setConfirmOpen(false)}
        onConfirm={changeRecycler}
        busy={busy}
      />
    </>
  );
}
