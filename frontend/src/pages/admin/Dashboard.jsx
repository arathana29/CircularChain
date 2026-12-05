import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  IndianRupee,
  Package,
  ShieldCheck,
  TrendingUp,
  Users,
  Warehouse,
} from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { getDashboard, listFlagged } from '../../services/admin.js';
import {
  Badge,
  Card,
  ErrorState,
  LoadingBlock,
  PageHead,
  SectionHead,
  Stat,
} from '../../components/ui.jsx';
import { formatDateTime, formatMoney, formatNumber } from '../../utils/format.js';

export default function AdminDashboard() {
  const { t } = useTranslation();
  const { data, loading, error, reload } = useFetch(() => getDashboard(), []);
  const { data: flags } = useFetch(() => listFlagged(), []);

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  return (
    <>
      <PageHead title={t('admin.dashboardTitle')} subtitle={t('admin.flaggedSub')} />

      <div className="grid grid-4" style={{ marginBottom: 20 }}>
        <Stat label={t('admin.collectors')} value={data?.totalCollectors ?? 0} icon={<Users size={15} />} />
        <Stat label={t('admin.recyclers')} value={data?.totalRecyclers ?? 0} icon={<Warehouse size={15} />} />
        <Stat
          label={t('admin.pending')}
          value={data?.pendingVerifications ?? 0}
          icon={<Clock size={15} />}
          note={t('admin.verifyHint')}
        />
        <Stat label={t('admin.activeLots')} value={data?.activeLots ?? 0} icon={<Package size={15} />} accent />
      </div>

      <div className="grid grid-4" style={{ marginBottom: 22 }}>
        <Stat label={t('admin.completed')} value={data?.completedTransactions ?? 0} icon={<CheckCircle2 size={15} />} />
        <Stat label={t('admin.value')} value={formatMoney(data?.totalRecordedValue)} icon={<IndianRupee size={15} />} />
        <Stat label={t('admin.earnings')} value={formatMoney(data?.totalCollectorEarnings)} icon={<TrendingUp size={15} />} />
        <Stat
          label={t('admin.priceRecords')}
          value={data?.totalPriceRecords ?? 0}
          icon={<ShieldCheck size={15} />}
          note={`${data?.sourcedPriceRecords ?? 0} ${t('admin.sourced')}`}
        />
      </div>

      <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 1.5fr) minmax(280px, 1fr)', alignItems: 'start' }}>
        <Card>
          <div className="card-head">
            <div>
              <div className="card-title">{t('admin.activity')}</div>
              <div className="card-sub">{t('lots.timeline')}</div>
            </div>
            <Link className="btn btn-ghost btn-sm" to="/admin/transactions">
              {t('common.viewAll')}
            </Link>
          </div>

          {data?.recentActivity?.length ? (
            <ul className="timeline">
              {data.recentActivity.map((item, index) => (
                <li key={`${item.at}-${index}`}>
                  <span className={`timeline-dot ${index === 0 ? 'done' : ''}`}>
                    <span className="dot" />
                  </span>
                  <div className="timeline-body">
                    <div className="timeline-title">{item.message}</div>
                    <div className="timeline-meta">
                      {formatDateTime(item.at)} · {item.type}
                    </div>
                  </div>
                </li>
              ))}
            </ul>
          ) : (
            <span className="small muted">{t('admin.noActivity')}</span>
          )}
        </Card>

        <div className="stack">
          <Card>
            <div className="row-between">
              <div>
                <div className="card-title">{t('admin.flaggedTitle')}</div>
                <div className="card-sub">{t('admin.flaggedSub')}</div>
              </div>
              <Badge tone={flags?.length ? 'amber' : 'green'}>{flags?.length || 0}</Badge>
            </div>
            <div className="stack-sm" style={{ marginTop: 12 }}>
              {(flags || []).slice(0, 4).map((flag, index) => (
                <div key={index} className="row" style={{ gap: 9, alignItems: 'flex-start' }}>
                  <AlertTriangle size={15} style={{ color: 'var(--warn)', marginTop: 2 }} />
                  <span className="small">{flag.message}</span>
                </div>
              ))}
              {!flags?.length ? <span className="small muted">{t('admin.flaggedEmpty')}</span> : null}
            </div>
            <Link className="btn btn-secondary btn-sm" to="/admin/transactions" style={{ marginTop: 12 }}>
              {t('admin.transactionsTitle')}
            </Link>
          </Card>

          <Card>
            <div className="card-title">{t('admin.pricesTitle')}</div>
            <div className="card-sub">{t('admin.simulatedWarning')}</div>
            <div className="row" style={{ gap: 8, marginTop: 12 }}>
              <Badge tone="green">{formatNumber(data?.sourcedPriceRecords, 0)} {t('admin.sourced')}</Badge>
              <Badge tone="amber">
                {formatNumber((data?.totalPriceRecords ?? 0) - (data?.sourcedPriceRecords ?? 0), 0)} {t('admin.simulated')}
              </Badge>
            </div>
            <Link className="btn btn-primary btn-sm" to="/admin/prices" style={{ marginTop: 12 }}>
              {t('admin.addPrice')}
            </Link>
          </Card>
        </div>
      </div>

      <SectionHead title={t('admin.usersTitle')} />
      <div className="grid grid-3">
        <Link className="tile" to="/admin/recyclers">
          <div className="row" style={{ gap: 10 }}>
            <span className="tile-icon"><ShieldCheck size={19} /></span>
            <div>
              <div className="tile-title">{t('admin.recyclersTitle')}</div>
              <div className="tile-sub">{data?.pendingVerifications} {t('admin.pending')}</div>
            </div>
          </div>
        </Link>
        <Link className="tile" to="/admin/users">
          <div className="row" style={{ gap: 10 }}>
            <span className="tile-icon"><Users size={19} /></span>
            <div>
              <div className="tile-title">{t('admin.usersTitle')}</div>
              <div className="tile-sub">{t('admin.usersSub')}</div>
            </div>
          </div>
        </Link>
        <Link className="tile" to="/admin/transactions">
          <div className="row" style={{ gap: 10 }}>
            <span className="tile-icon"><IndianRupee size={19} /></span>
            <div>
              <div className="tile-title">{t('admin.transactionsTitle')}</div>
              <div className="tile-sub">{t('admin.transactionsSub')}</div>
            </div>
          </div>
        </Link>
      </div>
    </>
  );
}
