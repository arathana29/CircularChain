import { Link } from 'react-router-dom';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  ArrowRight,
  BatteryWarning,
  Camera,
  CheckCircle2,
  Clock,
  IndianRupee,
  Package,
  Search,
  TrendingUp,
  Wallet,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext.jsx';
import { useFetch } from '../../hooks/useFetch.js';
import { getSummary } from '../../services/ledger.js';
import { listLots } from '../../services/lots.js';
import { listMaterials } from '../../services/materials.js';
import { getPriceStats } from '../../services/prices.js';
import { Card, EmptyState, LoadingBlock, PageHead, SectionHead, Stat } from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';
import { formatDateTime, formatMoney, formatNumber, photoUrl, shortId } from '../../utils/format.js';

export default function CollectorDashboard() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const { data: summary, loading } = useFetch(() => getSummary(), []);
  const { data: lots } = useFetch(() => listLots(), []);
  const { data: materials } = useFetch(() => listMaterials(), []);
  const [snapshot, setSnapshot] = useState(null);

  useEffect(() => {
    if (!materials?.length) return;
    let cancelled = false;
    getPriceStats(materials[0].id)
      .then((stats) => {
        if (!cancelled) setSnapshot(stats);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [materials]);

  const quickActions = [
    { to: '/collector/new-lot', title: 'collector.newLotAction', sub: 'collector.newLotActionSub', icon: Camera },
    { to: '/collector/prices', title: 'collector.priceAction', sub: 'collector.priceActionSub', icon: TrendingUp },
    { to: '/collector/matches', title: 'collector.matchAction', sub: 'collector.matchActionSub', icon: Search },
    { to: '/collector/lots', title: 'collector.lotsAction', sub: 'collector.lotsActionSub', icon: Package },
    { to: '/collector/earnings', title: 'collector.earningsAction', sub: 'collector.earningsActionSub', icon: Wallet },
    { to: '/collector/safety', title: 'collector.safetyAction', sub: 'collector.safetyActionSub', icon: BatteryWarning },
  ];

  const recent = (lots || []).slice(0, 5);

  return (
    <>
      <PageHead
        title={t('collector.greeting', { name: user?.name?.split(' ')[0] || '' })}
        subtitle={t('collector.greetingSub')}
        actions={
          <Link className="btn btn-primary" to="/collector/new-lot">
            <Camera size={17} /> {t('collector.newLotAction')}
          </Link>
        }
      />

      {loading && !summary ? (
        <LoadingBlock label={t('common.loading')} />
      ) : (
        <div className="grid grid-4" style={{ marginBottom: 22 }}>
          <Stat
            label={t('collector.totalEarnings')}
            value={formatMoney(summary?.totalEarned)}
            note={t('collector.earningsActionSub')}
            icon={<IndianRupee size={15} />}
            accent
          />
          <Stat
            label={t('collector.activeLots')}
            value={formatNumber(summary?.activeLots ?? 0, 0)}
            note={t('matches.title')}
            icon={<Clock size={15} />}
          />
          <Stat
            label={t('collector.completedLots')}
            value={formatNumber(summary?.completedTransactions ?? 0, 0)}
            note={t('earnings.title')}
            icon={<CheckCircle2 size={15} />}
          />
          <Stat
            label={t('collector.pendingEarnings')}
            value={formatMoney(summary?.pendingEarnings)}
            note={t('earnings.pendingNote').slice(0, 60) + '…'}
            icon={<Wallet size={15} />}
          />
        </div>
      )}

      <SectionHead title={t('collector.quickActions')} />
      <div className="grid grid-3" style={{ marginBottom: 26 }}>
        {quickActions.map((action) => (
          <Link key={action.to} to={action.to} className="tile">
            <div className="row" style={{ gap: 12 }}>
              <span className="tile-icon">
                <action.icon size={20} />
              </span>
              <span>
                <span className="tile-title" style={{ display: 'block' }}>
                  {t(action.title)}
                </span>
                <span className="tile-sub">{t(action.sub)}</span>
              </span>
              <ArrowRight size={16} className="muted" style={{ marginLeft: 'auto' }} />
            </div>
          </Link>
        ))}
      </div>

      <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 1.6fr) minmax(260px, 1fr)', alignItems: 'start' }}>
        <Card>
          <div className="card-head">
            <div>
              <div className="card-title">{t('collector.recentActivity')}</div>
              <div className="card-sub">{t('lots.subtitle')}</div>
            </div>
            <Link className="btn btn-ghost btn-sm" to="/collector/lots">
              {t('common.viewAll')}
            </Link>
          </div>

          {recent.length === 0 ? (
            <EmptyState
              icon={<Package size={22} />}
              title={t('lots.empty')}
              text={t('collector.noLots')}
              action={
                <Link className="btn btn-primary btn-sm" to="/collector/new-lot">
                  {t('collector.createFirst')}
                </Link>
              }
            />
          ) : (
            <div className="list">
              {recent.map((lot) => (
                <Link key={lot.id} to={`/collector/lots/${lot.id}`} className="list-row" style={{ color: 'inherit' }}>
                  <span className="list-thumb">
                    {lot.photoPath ? (
                      <img src={photoUrl(lot.photoPath)} alt="" />
                    ) : (
                      <MaterialIcon code={lot.materialNames?.[0]} size={18} />
                    )}
                  </span>
                  <span className="list-main">
                    <span className="list-title">
                      {lot.materialName}
                      <StatusBadge status={lot.status} />
                    </span>
                    <span className="list-sub">
                      {shortId(lot.id)} · {formatNumber(lot.estimatedWeightKg)} kg · {lot.city || '—'}
                    </span>
                  </span>
                  <span className="list-end small muted nowrap">{formatDateTime(lot.createdAt)}</span>
                </Link>
              ))}
            </div>
          )}
        </Card>

        <Card>
          <div className="card-head">
            <div>
              <div className="card-title">{t('collector.priceSnapshot')}</div>
              <div className="card-sub">{snapshot?.materialName || materials?.[0]?.name || ''}</div>
            </div>
            <MaterialIcon code={materials?.[0]?.code} size={20} />
          </div>

          {!snapshot ? (
            <div className="skeleton" style={{ height: 96 }} />
          ) : snapshot.available ? (
            <div className="stack-sm">
              <div className="row-between">
                <span className="muted small">{t('price.range')}</span>
                <span className={`badge ${snapshot.reliable ? 'badge-green' : 'badge-amber'}`}>
                  {snapshot.reliable ? t('price.reliable') : t('price.indicative')}
                </span>
              </div>
              <div className="nums" style={{ fontSize: '1.45rem', fontWeight: 650, color: 'var(--green-900)' }}>
                {formatMoney(snapshot.lowerPrice)} – {formatMoney(snapshot.upperPrice)}
              </div>
              <div className="small muted">
                {t('price.midpoint')}: <strong className="nums">{formatMoney(snapshot.midpoint)}</strong> ·{' '}
                {t('price.samples', { count: snapshot.sampleCount, days: snapshot.windowDays })}
              </div>
              <div className="price-meter">
                <div className="price-meter-track">
                  <span className="price-meter-marker" style={{ left: '50%' }} />
                </div>
                <div className="price-meter-labels">
                  <span>{formatMoney(snapshot.lowerPrice)}</span>
                  <span>{formatMoney(snapshot.upperPrice)}</span>
                </div>
              </div>
              <Link className="btn btn-secondary btn-sm" to="/collector/prices">
                {t('collector.priceAction')} <ArrowRight size={15} />
              </Link>
            </div>
          ) : (
            <div className="stack-sm">
              <div className="form-alert warn">
                <span>
                  <strong>{t('price.unavailable')}.</strong>{' '}
                  {t('price.unavailableHelp', {
                    material: snapshot.materialName,
                    days: snapshot.windowDays,
                  })}
                </span>
              </div>
              {snapshot.demoSamples?.length ? (
                <span className="badge badge-terracotta">{t('price.demoTitle')}</span>
              ) : null}
              <Link className="btn btn-secondary btn-sm" to="/collector/prices">
                {t('collector.priceAction')} <ArrowRight size={15} />
              </Link>
            </div>
          )}
        </Card>
      </div>
    </>
  );
}
