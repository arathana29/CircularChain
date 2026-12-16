import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { CheckCircle2, Clock, IndianRupee, Info, Wallet } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { getSummary } from '../../services/ledger.js';
import {
  Badge,
  Card,
  EmptyState,
  ErrorState,
  LoadingBlock,
  PageHead,
  Stat,
} from '../../components/ui.jsx';
import { formatDate, formatDateTime, formatMoney } from '../../utils/format.js';

export default function Earnings() {
  const { t } = useTranslation();
  const { data, loading, error, reload } = useFetch(() => getSummary(), []);

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  const entries = data?.entries || [];
  const chartData = [...entries]
    .reverse()
    .slice(-8)
    .map((entry) => ({
      name: `#${entry.lotId}`,
      amount: Number(entry.amount),
      date: formatDate(entry.createdAt),
    }));

  return (
    <>
      <PageHead title={t('earnings.title')} subtitle={t('earnings.subtitle')} />

      <div className="grid grid-4" style={{ marginBottom: 20 }}>
        <Stat
          label={t('earnings.totalEarned')}
          value={formatMoney(data?.totalEarned)}
          icon={<IndianRupee size={15} />}
          accent
        />
        <Stat label={t('earnings.pending')} value={formatMoney(data?.pendingEarnings)} icon={<Clock size={15} />} />
        <Stat
          label={t('earnings.transactions')}
          value={data?.completedTransactions ?? 0}
          icon={<CheckCircle2 size={15} />}
        />
        <Stat label={t('earnings.average')} value={formatMoney(data?.averagePerTransaction)} icon={<Wallet size={15} />} />
      </div>

      <div className="split">
        <Card>
          <div className="card-head">
            <div>
              <div className="card-title">{t('earnings.history')}</div>
              <div className="card-sub">{t('earnings.adjusted')}</div>
            </div>
            <Badge tone="grey">{entries.length}</Badge>
          </div>

          {entries.length === 0 ? (
            <EmptyState
              icon={<Wallet size={22} />}
              title={t('earnings.empty')}
              text={t('earnings.emptyText')}
              action={<Link className="btn btn-primary btn-sm" to="/collector/new-lot">{t('collector.newLotAction')}</Link>}
            />
          ) : (
            <div className="table-wrap" style={{ border: 0 }}>
              <table className="data">
                <thead>
                  <tr>
                    <th>{t('lots.lot')}</th>
                    <th>{t('lots.material')}</th>
                    <th>{t('common.date')}</th>
                    <th>{t('lots.recycler')}</th>
                    <th style={{ textAlign: 'right' }}>{t('common.amount')}</th>
                  </tr>
                </thead>
                <tbody>
                  {entries.map((entry) => (
                    <tr key={entry.id}>
                      <td>
                        <Link to={`/collector/lots/${entry.lotId}`}>#{entry.lotId}</Link>
                      </td>
                      <td>{entry.materialName}</td>
                      <td className="nowrap small">{formatDateTime(entry.createdAt)}</td>
                      <td className="small">{entry.recyclerName}</td>
                      <td style={{ textAlign: 'right' }}>
                        <span className="amount">{formatMoney(entry.amount)}</span>
                        {entry.entryType === 'ADJUSTMENT' ? (
                          <div>
                            <Badge tone="amber">{t('earnings.entryAdjustment')}</Badge>
                          </div>
                        ) : null}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>

        <div className="stack">
          <Card>
            <div className="card-title">{formatMoney(data?.totalEarned)}</div>
            <div className="card-sub">{t('earnings.completed')}</div>
            {chartData.length >= 2 ? (
              <div style={{ height: 200, marginTop: 12 }}>
                <ResponsiveContainer>
                  <BarChart data={chartData} margin={{ top: 6, right: 4, left: -20, bottom: 0 }}>
                    <CartesianGrid stroke="#EDE9E1" vertical={false} />
                    <XAxis dataKey="name" tick={{ fontSize: 11, fill: '#65706A' }} axisLine={false} tickLine={false} />
                    <YAxis tick={{ fontSize: 11, fill: '#65706A' }} axisLine={false} tickLine={false} />
                    <Tooltip
                      formatter={(value) => [formatMoney(value), t('common.amount')]}
                      labelFormatter={(label, payload) => payload?.[0]?.payload?.date || label}
                      contentStyle={{ borderRadius: 12, border: '1px solid #E7E2D9', fontSize: 12 }}
                    />
                    <Bar dataKey="amount" fill="#3F7655" radius={[6, 6, 0, 0]} maxBarSize={38} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            ) : entries.length === 0 ? (
              <p className="small muted" style={{ marginTop: 10 }}>
                {t('earnings.emptyText')}
              </p>
            ) : (
              <p className="small muted" style={{ marginTop: 10 }}>
                {t('earnings.chartNeedsTwo')}
              </p>
            )}
          </Card>

          <Card style={{ background: 'var(--surface-2)' }}>
            <div className="row" style={{ gap: 9, alignItems: 'flex-start' }}>
              <Info size={17} className="muted" style={{ marginTop: 2 }} />
              <p className="small muted">{t('earnings.pendingNote')}</p>
            </div>
          </Card>
        </div>
      </div>
    </>
  );
}
