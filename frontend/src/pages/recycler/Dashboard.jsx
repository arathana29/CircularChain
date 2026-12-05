import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ArrowRight,
  CheckCircle2,
  Clock,
  IndianRupee,
  ShieldAlert,
  ShieldCheck,
  Truck,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext.jsx';
import { useFetch } from '../../hooks/useFetch.js';
import { getStats, listIncoming } from '../../services/recycler.js';
import {
  Badge,
  Card,
  EmptyState,
  LoadingBlock,
  PageHead,
  SectionHead,
  Stat,
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';
import { formatDateTime, formatMoney, formatNumber, shortId } from '../../utils/format.js';

export default function RecyclerDashboard() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const { data: stats, loading } = useFetch(() => getStats(), []);
  const { data: incoming } = useFetch(() => listIncoming(), []);

  const recent = (incoming || []).slice(0, 4);
  const awaiting = (incoming || []).filter((lot) => lot.status === 'MATCHED');

  return (
    <>
      <PageHead
        title={t('recycler.greeting', { name: user?.name || '' })}
        subtitle={t('recycler.incomingSub')}
        actions={
          <Link className="btn btn-primary" to="/recycler/lots">
            <Truck size={17} /> {t('nav.incoming')}
          </Link>
        }
      />

      {!user?.authorized ? (
        <div className="form-alert warn" style={{ marginBottom: 18 }}>
          <ShieldAlert size={17} />
          <div>
            <strong>{t('auth.pendingTitle')}</strong>
            <div className="small">{t('auth.pendingText')}</div>
          </div>
        </div>
      ) : null}

      {loading && !stats ? (
        <LoadingBlock label={t('common.loading')} />
      ) : (
        <div className="grid grid-4" style={{ marginBottom: 22 }}>
          <Stat label={t('recycler.awaiting')} value={stats?.awaitingResponse ?? 0} icon={<Clock size={15} />} accent />
          <Stat label={t('recycler.inProgress')} value={stats?.inProgress ?? 0} icon={<Truck size={15} />} />
          <Stat label={t('recycler.completed')} value={stats?.completed ?? 0} icon={<CheckCircle2 size={15} />} />
          <Stat label={t('recycler.totalPaid')} value={formatMoney(stats?.totalEarned)} icon={<IndianRupee size={15} />} />
        </div>
      )}

      <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 1.5fr) minmax(260px, 1fr)', alignItems: 'start' }}>
        <Card>
          <div className="card-head">
            <div>
              <div className="card-title">{t('recycler.incomingTitle')}</div>
              <div className="card-sub">{t('recycler.incomingSub')}</div>
            </div>
            <Link className="btn btn-ghost btn-sm" to="/recycler/lots">
              {t('common.viewAll')}
            </Link>
          </div>

          {recent.length === 0 ? (
            <EmptyState
              icon={<Truck size={22} />}
              title={t('recycler.empty')}
              text={t('recycler.emptyText')}
            />
          ) : (
            <div className="list">
              {recent.map((lot) => (
                <Link key={lot.lotId} to="/recycler/lots" className="list-row" style={{ color: 'inherit' }}>
                  <span className="list-thumb">
                    <MaterialIcon code={lot.items?.[0]?.materialCode} size={18} />
                  </span>
                  <span className="list-main">
                    <span className="list-title">
                      {lot.items?.map((item) => t(`materials.${item.materialCode}`, item.materialName)).join(', ')}
                      <StatusBadge status={lot.status} />
                    </span>
                    <span className="list-sub">
                      {shortId(lot.lotId)} · {formatNumber(lot.estimatedWeightKg)} kg · {lot.collectorName}
                    </span>
                  </span>
                  <span className="list-end small muted nowrap">{formatDateTime(lot.createdAt)}</span>
                </Link>
              ))}
            </div>
          )}
        </Card>

        <div className="stack">
          <Card>
            <div className="card-title">{t('recycler.reliability')}</div>
            <div className="row" style={{ gap: 10, marginTop: 12 }}>
              <ShieldCheck size={22} style={{ color: 'var(--green-600)' }} />
              <span className="nums" style={{ fontSize: '1.8rem', fontWeight: 680, color: 'var(--green-900)' }}>
                {formatNumber((stats?.reliability ?? 0) * 100, 0)}%
              </span>
            </div>
            <div className="price-meter" style={{ marginTop: 10 }}>
              <div className="price-meter-track">
                <span
                  className="price-meter-marker"
                  style={{ left: `${Math.min(100, Math.max(0, (stats?.reliability ?? 0) * 100))}%` }}
                />
              </div>
            </div>
            <p className="small muted" style={{ marginTop: 10 }}>
              {t('recycler.minQty')}: <strong className="nums">{formatNumber(stats?.minQuantityKg)} kg</strong>
              <br />
              {t('recycler.pricesSub')}
            </p>
            <Link className="btn btn-secondary btn-sm" to="/recycler/prices">
              {t('recycler.pricesTitle')} <ArrowRight size={15} />
            </Link>
          </Card>

          <Card>
            <div className="row-between">
              <div>
                <div className="card-title">{t('recycler.awaiting')}</div>
                <div className="card-sub">{t('matches.title')}</div>
              </div>
              <Badge tone={awaiting.length ? 'amber' : 'green'}>{awaiting.length}</Badge>
            </div>
            <Link className="btn btn-primary btn-sm" to="/recycler/lots" style={{ marginTop: 12 }}>
              {t('recycler.viewConfirm')}
            </Link>
          </Card>
        </div>
      </div>
    </>
  );
}
