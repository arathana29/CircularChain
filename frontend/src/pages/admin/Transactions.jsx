import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { AlertTriangle, Receipt, Package, Scale } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { listDisputes, listFlagged, listLots, listTransactions } from '../../services/admin.js';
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
  const [txPage, setTxPage] = useState(0);
  const [lotPage, setLotPage] = useState(0);
  const { data: transactions, loading, error, reload } = useFetch(() => listTransactions(txPage, 20), [txPage]);
  const { data: lots } = useFetch(() => listLots(lotPage, 20), [lotPage]);
  const { data: flags } = useFetch(() => listFlagged(), []);
  const { data: disputes } = useFetch(() => listDisputes(), []);
  const txRows = transactions?.items || [];
  const lotRows = lots?.items || [];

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
        action={<Badge tone="grey">{transactions?.totalItems || 0}</Badge>}
      />

      {txRows.length ? (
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
              {txRows.map((row) => (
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
        <div className="row" style={{ gap: 8, marginBottom: 24 }}>
          <button type="button" className="btn btn-secondary btn-sm" disabled={txPage === 0}
            onClick={() => setTxPage((value) => Math.max(0, value - 1))}>
            {t('common.previous')}
          </button>
          <button type="button" className="btn btn-secondary btn-sm"
            disabled={txPage + 1 >= (transactions?.totalPages || 1)}
            onClick={() => setTxPage((value) => value + 1)}>
            {t('common.next')}
          </button>
        </div>
        </>
      ) : (
        <p className="small muted">{t('admin.noTransactions')}</p>
      )}

      <Card style={{ marginBottom: 24 }}>
        <div className="row-between" style={{ marginBottom: 10 }}>
          <div className="row" style={{ gap: 8 }}>
            <Scale size={17} style={{ color: 'var(--danger)' }} />
            <span className="card-title">{t('admin.disputesTitle')}</span>
          </div>
          <Badge tone={disputes?.length ? 'red' : 'green'}>{disputes?.length || 0}</Badge>
        </div>
        {disputes?.length ? (
          <div className="list">
            {disputes.map((dispute) => (
              <div className="list-row" key={dispute.handoverId}>
                <div className="list-main">
                  <div className="list-title small">
                    {shortId(dispute.lotId)} · {dispute.collectorName} → {dispute.recyclerName}
                  </div>
                  <div className="list-sub">
                    {formatNumber(dispute.actualWeightKg)} kg · {formatMoney(dispute.finalPricePerKg)}/kg ·{' '}
                    {formatMoney(dispute.totalAmount)} · {formatDateTime(dispute.rejectedAt)}
                  </div>
                  {dispute.reason ? <div className="tiny muted">{dispute.reason}</div> : null}
                </div>
                <Badge tone="red">{t('status.DISPUTED')}</Badge>
              </div>
            ))}
          </div>
        ) : (
          <span className="small muted">{t('admin.disputesEmpty')}</span>
        )}
      </Card>

      <SectionHead
        title={
          <span className="row" style={{ gap: 8 }}>
            <Package size={17} /> {t('nav.myLots')}
          </span>
        }
        action={<Badge tone="grey">{lots?.totalItems || 0}</Badge>}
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
            {lotRows.map((lot) => (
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
            {!lotRows.length ? (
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
      <div className="row" style={{ gap: 8, marginTop: 12 }}>
        <button type="button" className="btn btn-secondary btn-sm" disabled={lotPage === 0}
          onClick={() => setLotPage((value) => Math.max(0, value - 1))}>
          {t('common.previous')}
        </button>
        <button type="button" className="btn btn-secondary btn-sm"
          disabled={lotPage + 1 >= (lots?.totalPages || 1)}
          onClick={() => setLotPage((value) => value + 1)}>
          {t('common.next')}
        </button>
      </div>
    </>
  );
}
