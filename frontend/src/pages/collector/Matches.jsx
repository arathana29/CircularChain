import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ArrowRight,
  Award,
  BadgeCheck,
  Boxes,
  Calculator,
  MapPin,
  Package,
  Truck,
} from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { getLot, getMatches, listLots, selectRecycler } from '../../services/lots.js';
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
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';
import { formatMoney, formatNumber, shortId } from '../../utils/format.js';

export default function Matches() {
  const { t } = useTranslation();
  const { lotId } = useParams();
  const navigate = useNavigate();
  const { push } = useToast();
  const [pending, setPending] = useState(null);
  const [busy, setBusy] = useState(false);

  if (!lotId) {
    return <LotPicker />;
  }

  return (
    <LotMatches
      key={lotId}
      lotId={lotId}
      onSelect={setPending}
      pending={pending}
      setPending={setPending}
      busy={busy}
      setBusy={setBusy}
      navigate={navigate}
      push={push}
      t={t}
    />
  );
}

function LotPicker() {
  const { t } = useTranslation();
  const { data: lots, loading, error, reload } = useFetch(() => listLots(), []);
  const candidates = (lots || []).filter((lot) =>
    ['SYNCED', 'MATCHED', 'REJECTED'].includes(lot.status)
  );

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  return (
    <>
      <PageHead
        title={t('matches.title')}
        subtitle={t('matches.subtitle')}
        actions={
          <Link className="btn btn-secondary" to="/collector/new-lot">
            {t('collector.newLotAction')}
          </Link>
        }
      />

      {candidates.length === 0 ? (
        <EmptyState
          icon={<Package size={22} />}
          title={t('lots.empty')}
          text={t('matches.noMatchesHelp')}
          action={
            <Link className="btn btn-primary" to="/collector/new-lot">
              {t('collector.createFirst')}
            </Link>
          }
        />
      ) : (
        <div className="grid grid-2">
          {candidates.map((lot) => (
            <Card key={lot.id} className="tight">
              <div className="row-between">
                <div className="row" style={{ gap: 12 }}>
                  <span className="list-thumb">
                    <MaterialIcon code={lot.materialNames?.[0]} size={18} />
                  </span>
                  <span>
                    <div className="list-title">
                      {lot.materialName} <StatusBadge status={lot.status} />
                    </div>
                    <div className="list-sub">
                      {shortId(lot.id)} · {formatNumber(lot.estimatedWeightKg)} kg · {lot.city || '—'}
                    </div>
                  </span>
                </div>
                <Link className="btn btn-primary btn-sm" to={`/collector/matches/${lot.id}`}>
                  {t('collector.seeMatches')} <ArrowRight size={15} />
                </Link>
              </div>
            </Card>
          ))}
        </div>
      )}
    </>
  );
}

function LotMatches({ lotId, pending, setPending, busy, setBusy, navigate, push, t }) {
  const { data, loading, error, reload } = useFetch(() => getMatches(lotId), [lotId]);
  const { data: lot } = useFetch(() => getLot(lotId), [lotId]);

  const confirmSelection = async () => {
    if (!pending) return;
    setBusy(true);
    try {
      await selectRecycler(lotId, pending.recyclerId);
      push(t('matches.selected'), 'success');
      navigate(`/collector/lots/${lotId}`);
    } catch (err) {
      push(err.message || t('matches.chooseError'), 'error');
      setPending(null);
    } finally {
      setBusy(false);
    }
  };

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  return (
    <>
      <PageHead
        title={t('matches.title')}
        subtitle={t('matches.forLot', {
          id: lotId,
          weight: formatNumber(data?.estimatedWeightKg, 1),
          material: (data?.materialNames || []).join(', '),
        })}
        actions={
          <Link className="btn btn-secondary" to={`/collector/lots/${lotId}`}>
            {t('lots.detailTitle')}
          </Link>
        }
      />

      {!data?.locationAvailable ? (
        <div className="form-alert warn" style={{ marginBottom: 16 }}>
          <MapPin size={17} />
          <div>
            <div>{t('matches.noLocation')}</div>
            <span className="small">
              {t('matches.noMatchesHelp')}
            </span>
          </div>
        </div>
      ) : null}

      {data?.matches?.length ? (
        <div className="stack">
          {data.matches.map((match, index) => (
            <Card key={match.recyclerId} className={index === 0 ? 'best' : ''}>
              <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 1.4fr) minmax(0, 1fr) auto', alignItems: 'center', gap: 18 }}>
                <div>
                  <div className="row" style={{ gap: 8 }}>
                    {index === 0 ? (
                      <Badge tone="green">
                        <Award size={12} /> {t('matches.best')}
                      </Badge>
                    ) : null}
                    <span className="card-title">{match.name}</span>
                  </div>
                  <div className="row small muted" style={{ gap: 10, marginTop: 6 }}>
                    <span className="row" style={{ gap: 4 }}>
                      <BadgeCheck size={14} /> {match.authorizationNo}
                    </span>
                    <span className="row" style={{ gap: 4 }}>
                      <MapPin size={14} /> {match.city}
                    </span>
                    <span className="row" style={{ gap: 4 }}>
                      <Truck size={14} /> {formatNumber(match.distanceKm, 1)} km
                    </span>
                  </div>
                  <p className="small" style={{ marginTop: 10, color: 'var(--text-soft)', maxWidth: '62ch' }}>
                    {match.explanation}
                  </p>
                  <div className="row" style={{ gap: 8, marginTop: 10 }}>
                    <Badge tone={match.quantityCompatible ? 'green' : 'amber'}>
                      <Boxes size={12} />
                      {match.quantityCompatible ? t('matches.quantityOk') : t('matches.poolingBadge')}
                    </Badge>
                    <Badge tone="grey">
                      {t('matches.reliability')}: {formatNumber(match.reliability * 100, 0)}%
                    </Badge>
                    <Badge tone="blue">
                      {t('matches.quantityFit')}: {formatNumber(match.quantityFit, 2)}
                    </Badge>
                  </div>
                </div>

                <div className="stack-sm">
                  <div className="row-between small">
                    <span className="muted">{t('matches.price')}</span>
                    <strong className="nums">{formatMoney(match.pricePerKg)}</strong>
                  </div>
                  <div className="row-between small">
                    <span className="muted">{t('matches.gross')}</span>
                    <span className="nums">{formatMoney(match.grossValue)}</span>
                  </div>
                  <div className="row-between small">
                    <span className="muted">{t('matches.transport')}</span>
                    <span className="nums">− {formatMoney(match.transportCost)}</span>
                  </div>
                  <hr className="divider" />
                  <div className="row-between">
                    <span className="small strong">{t('matches.netReturn')}</span>
                    <strong className="nums" style={{ fontSize: '1.15rem', color: 'var(--green-800)' }}>
                      {formatMoney(match.netReturn)}
                    </strong>
                  </div>
                  <div className="row-between small">
                    <span className="muted">{t('matches.score')}</span>
                    <Badge tone="green">{formatNumber(match.score, 1)}</Badge>
                  </div>
                </div>

                <div style={{ minWidth: 160 }}>
                  <button
                    type="button"
                    className="btn btn-primary btn-block"
                    onClick={() => setPending(match)}
                    disabled={busy || lot?.status === 'COMPLETED' || lot?.status === 'HANDED_OVER'}
                  >
                    {t('matches.select')}
                  </button>
                  <div className="tiny muted center" style={{ marginTop: 6 }}>
                    {match.minQuantityKg > 0
                      ? `${t('recycler.minQty')}: ${formatNumber(match.minQuantityKg)} kg`
                      : '—'}
                  </div>
                </div>
              </div>
            </Card>
          ))}

          <Card className="flat" style={{ background: 'var(--surface-2)' }}>
            <div className="row" style={{ gap: 10, alignItems: 'flex-start' }}>
              <Calculator size={18} className="muted" />
              <div>
                <div className="small strong">{t('matches.criteria')}</div>
                <p className="small muted" style={{ marginTop: 4 }}>
                  {t('matches.criteriaText', { cost: data?.criteria?.costPerKm ?? '6' })}
                </p>
                <p className="tiny muted" style={{ marginTop: 4 }}>
                  Distances are straight-line estimates multiplied by a road factor of{' '}
                  {data?.criteria?.roadFactor ?? '1.3'}. They are not exact road distances.
                </p>
              </div>
            </div>
          </Card>
        </div>
      ) : (
        <EmptyState
          icon={<Package size={22} />}
          title={t('matches.noMatches')}
          text={data?.message || t('matches.noMatchesHelp')}
          action={
            <Link className="btn btn-secondary" to="/collector/prices">
              {t('collector.priceAction')}
            </Link>
          }
        />
      )}

      <ConfirmDialog
        open={Boolean(pending)}
        title={t('matches.confirmTitle')}
        text={t('matches.confirmText', { name: pending?.name || '' })}
        confirmLabel={busy ? <Spinner light /> : t('matches.confirmYes', { name: pending?.name || '' })}
        cancelLabel={t('common.cancel')}
        onCancel={() => setPending(null)}
        onConfirm={confirmSelection}
        busy={busy}
      />
    </>
  );
}
