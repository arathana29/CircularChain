import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { History, Info, Truck } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { listTransactions } from '../../services/recycler.js';
import {
  Badge,
  Card,
  EmptyState,
  ErrorState,
  LoadingBlock,
  PageHead,
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import { formatDateTime, formatMoney, formatNumber, shortId } from '../../utils/format.js';

const HANDOVER_TONE = {
  COMPLETED: 'green',
  PENDING_CONFIRMATION: 'amber',
  DISPUTED: 'red',
  REJECTED: 'grey',
};

export default function RecyclerHistory() {
  const { t } = useTranslation();
  const { data, loading, error, reload } = useFetch(() => listTransactions(), []);
  const rows = data || [];

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  return (
    <>
      <PageHead
        title={t('recycler.historyTitle')}
        subtitle={t('recycler.historySub')}
        actions={
          <Link className="btn btn-secondary btn-sm" to="/recycler/lots">
            <Truck size={15} /> {t('nav.incoming')}
          </Link>
        }
      />

      <Card style={{ background: 'var(--surface-2)', marginBottom: 18 }}>
        <div className="row" style={{ gap: 9, alignItems: 'flex-start' }}>
          <Info size={17} className="muted" style={{ marginTop: 2 }} />
          <p className="small muted">{t('recycler.historyDisclaimer')}</p>
        </div>
      </Card>

      {rows.length === 0 ? (
        <EmptyState
          icon={<History size={22} />}
          title={t('recycler.historyEmpty')}
          text={t('recycler.historyEmptyText')}
        />
      ) : (
        <>
          <div className="row-between" style={{ marginBottom: 10 }}>
            <span className="small muted">{t('recycler.historyCount', { count: rows.length })}</span>
            <Badge tone="grey">{rows.length}</Badge>
          </div>
          <div className="table-wrap">
            <table className="data">
              <thead>
                <tr>
                  <th>{t('lots.lot')}</th>
                  <th>{t('lots.material')}</th>
                  <th>{t('common.weight')}</th>
                  <th>{t('common.pricePerKg')}</th>
                  <th>{t('recycler.recordedTotal')}</th>
                  <th>{t('recycler.handoverStatus')}</th>
                  <th>{t('handover.paymentStatus')}</th>
                  <th>{t('recycler.paymentMode')}</th>
                  <th>{t('handover.received')}</th>
                  <th>{t('common.date')}</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={row.handoverId}>
                    <td>
                      <div className="strong small">{shortId(row.lotId)}</div>
                      <StatusBadge status={row.lotStatus} />
                      <div className="tiny muted">{row.collectorName}</div>
                    </td>
                    <td className="small">{row.materialNames}</td>
                    <td className="nums small">{formatNumber(row.actualWeightKg)} kg</td>
                    <td className="nums small">{formatMoney(row.finalPricePerKg)}</td>
                    <td className="nums small strong">{formatMoney(row.totalAmount)}</td>
                    <td>
                      <Badge tone={HANDOVER_TONE[row.handoverStatus] || 'grey'}>
                        {row.handoverStatus}
                      </Badge>
                    </td>
                    <td className="small">
                      {row.payment ? (
                        <>
                          <Badge tone={row.payment.status === 'PAID' ? 'green' : 'amber'}>
                            {t(`status.${row.payment.status}`, row.payment.status)}
                          </Badge>
                          {row.payment.reference ? (
                            <div className="tiny muted" style={{ overflowWrap: 'anywhere' }}>
                              {row.payment.reference}
                            </div>
                          ) : null}
                        </>
                      ) : (
                        <span className="muted">{t('handover.noPayment')}</span>
                      )}
                    </td>
                    <td className="small">
                      {row.payment ? t(`recycler.payment.${row.payment.mode}`, row.payment.mode) : '—'}
                    </td>
                    <td className="small">
                      {row.payment ? (
                        row.payment.receiptConfirmed ? (
                          <Badge tone="green">{t('handover.received')}</Badge>
                        ) : (
                          <Badge tone="amber">{t('recycler.receiptPending')}</Badge>
                        )
                      ) : (
                        '—'
                      )}
                    </td>
                    <td className="small nowrap">
                      {formatDateTime(row.confirmedAt || row.submittedAt)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="table-scroll-hint">{t('common.tableScroll')}</p>
        </>
      )}
    </>
  );
}
