import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ArrowLeft,
  CloudOff,
  ImageOff,
  MapPin,
  RefreshCw,
  Search,
  Truck,
} from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { cancelSelection, getLot } from '../../services/lots.js';
import { getPriceStats } from '../../services/prices.js';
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
import { formatDateTime, formatMoney, formatNumber, photoUrl, shortId } from '../../utils/format.js';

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
  const [estimate, setEstimate] = useState(null);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!lot?.items?.length) return;
    let cancelled = false;
    getPriceStats(lot.items[0].materialId, { city: lot.city })
      .then((stats) => {
        if (!cancelled) setEstimate(stats);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [lot?.items, lot?.city]);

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
            {['SYNCED', 'MATCHED', 'REJECTED'].includes(lot.status) ? (
              <Link className="btn btn-primary btn-sm" to={`/collector/matches/${lot.id}`}>
                <Search size={15} /> {t('collector.matchAction')}
              </Link>
            ) : null}
          </>
        }
      />

      <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 1.4fr) minmax(280px, 1fr)', alignItems: 'start' }}>
        <div className="stack">
          <Card>
            <div className="grid" style={{ gridTemplateColumns: '180px 1fr', gap: 18 }}>
              <div
                style={{
                  borderRadius: 14,
                  overflow: 'hidden',
                  background: 'var(--surface-2)',
                  aspectRatio: '1 / 1',
                  display: 'grid',
                  placeItems: 'center',
                }}
              >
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
                    <div>
                      <div className="strong">{t(`materials.${item.materialCode}`, item.materialName)}</div>
                      <div className="small muted nums">
                        {formatNumber(item.estimatedWeightKg)} kg
                        {item.hazardous ? (
                          <Badge tone="amber" className="nowrap" style={{ marginLeft: 8 }}>
                            {t('safety.hazardBadge')}
                          </Badge>
                        ) : null}
                      </div>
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
                        {t(`status.${event.status}`, event.status)} — {event.note}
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
                  <Link className="btn btn-secondary btn-sm" to="/collector/prices">
                    {t('price.title')}
                  </Link>
                </div>
              ) : (
                <div className="stack-sm" style={{ marginTop: 10 }}>
                  <span className="badge badge-amber">{t('price.unavailable')}</span>
                  <span className="small muted">{estimate.message}</span>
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
                    {t('matches.select')} — change
                  </button>
                ) : null}
              </div>
            </Card>
          ) : null}

          {lot.handover ? (
            <Card>
              <div className="card-title">{t('lots.handover')}</div>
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
                  <span className="muted">{t('lots.confirmedAt')}</span>
                  <strong>{formatDateTime(lot.handover.confirmedAt)}</strong>
                </div>
                <Link className="btn btn-secondary btn-sm" to="/collector/earnings">
                  {t('nav.earnings')}
                </Link>
              </div>
            </Card>
          ) : null}
        </div>
      </div>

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
