import { useTranslation } from 'react-i18next';
import { AlertTriangle, Receipt, Package } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { listFlagged, listLots, listTransactions } from '../../services/admin.js';
import {
  Badge,
  Card,
  ErrorState,
  LoadingBlock,
  PageHead,
  SectionHead,
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import { formatDateTime, formatMoney, formatNumber, shortId } from '../../utils/format.js';

export default function AdminTransactions() {
  const { t } = useTranslation();
  const { data: transactions, loading, error, reload } = useFetch(() => listTransactions(), []);
  const { data: lots } = useFetch(() => listLots(), []);
  const { data: flags } = useFetch(() => listFlagged(), []);

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  return (
    <>
      <PageHead title={t('admin.transactionsTitle')} subtitle={t('admin.transactionsSub')} />

      <Card style={{ marginBottom: 20 }}>
        <div className="row-between" style={{ marginBottom: 10 }}>
          <div className="row" style={{ gap: 8 }}>
            <AlertTriangle size={17} style={{ color: 'var(--warn)' }} />
            <span className="card-title">{t('admin.flaggedTitle')}</span>
          </div>
          <Badge tone={flags?.length ? 'amber' : 'green'}>{flags?.length || 0}</Badge>
        </div>
        {flags?.length ? (
          <div className="list">
            {flags.map((flag, index) => (
              <div className="list-row" key={index}>
                <div className="list-main">
                  <div className="list-title small">{flag.message}</div>
                  <div className="list-sub">{formatDateTime(flag.at)}</div>
                </div>
                <Badge tone="amber">{flag.type}</Badge>
              </div>
            ))}
          </div>
        ) : (
          <span className="small muted">{t('admin.flaggedEmpty')}</span>
        )}
        <p className="tiny muted" style={{ marginTop: 8 }}>
          {t('admin.flaggedSub')}
        </p>
      </Card>

      <SectionHead
        title={
          <span className="row" style={{ gap: 8 }}>
            <Receipt size={17} /> {t('admin.transactionsTitle')}
          </span>
        }
        action={<Badge tone="grey">{transactions?.length || 0}</Badge>}
      />

      {transactions?.length ? (
        <>
        <div className="table-wrap" style={{ marginBottom: 24 }}>
          <table className="data">
            <thead>
              <tr>
                <th>{t('lots.lot')}</th>
                <th>{t('auth.collector')}</th>
                <th>{t('auth.recycler')}</th>
                <th>{t('common.weight')}</th>
                <th>{t('common.pricePerKg')}</th>
                <th>{t('common.total')}</th>
                <th>{t('recycler.paymentMode')}</th>
                <th>{t('common.date')}</th>
              </tr>
            </thead>
            <tbody>
              {transactions.map((row) => (
                <tr key={row.handoverId}>
                  <td className="strong small">{shortId(row.lotId)}</td>
                  <td className="small">{row.collectorName}</td>
                  <td className="small">{row.recyclerName}</td>
                  <td className="nums small">{formatNumber(row.actualWeightKg)} kg</td>
                  <td className="nums small">{formatMoney(row.finalPricePerKg)}</td>
                  <td className="nums small strong">{formatMoney(row.totalAmount)}</td>
                  <td className="small">{t(`recycler.payment.${row.paymentMode}`)}</td>
                  <td className="small nowrap">{formatDateTime(row.confirmedAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <p className="table-scroll-hint">{t('common.tableScroll')}</p>
        </>
      ) : (
        <p className="small muted">{t('admin.noTransactions')}</p>
      )}

      <SectionHead
        title={
          <span className="row" style={{ gap: 8 }}>
            <Package size={17} /> {t('nav.myLots')}
          </span>
        }
        action={<Badge tone="grey">{lots?.length || 0}</Badge>}
      />

      <div className="table-wrap">
        <table className="data">
          <thead>
            <tr>
              <th>{t('lots.lot')}</th>
              <th>{t('auth.collector')}</th>
              <th>{t('lots.material')}</th>
              <th>{t('common.weight')}</th>
              <th>{t('lots.recycler')}</th>
              <th>{t('common.status')}</th>
              <th>{t('common.date')}</th>
            </tr>
          </thead>
          <tbody>
            {(lots || []).map((lot) => (
              <tr key={lot.id}>
                <td className="strong small">{shortId(lot.id)}</td>
                <td className="small">{lot.collectorName}</td>
                <td className="small">{lot.materialNames}</td>
                <td className="nums small">{formatNumber(lot.estimatedWeightKg)} kg</td>
                <td className="small">{lot.recyclerName || '—'}</td>
                <td>
                  <StatusBadge status={lot.status} />
                </td>
                <td className="small nowrap">{formatDateTime(lot.createdAt)}</td>
              </tr>
            ))}
            {!lots?.length ? (
              <tr>
                <td colSpan={7} className="center muted small" style={{ padding: 26 }}>
                  {t('common.noData')}
                </td>
              </tr>
            ) : null}
          </tbody>
        </table>
      </div>
      <p className="table-scroll-hint">{t('common.tableScroll')}</p>
    </>
  );
}
