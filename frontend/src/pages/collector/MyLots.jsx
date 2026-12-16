import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { CloudOff, Package, Plus, RefreshCw } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { useSync } from '../../hooks/useSync.js';
import { listLots } from '../../services/lots.js';
import { listMaterials } from '../../services/materials.js';
import { listPendingLots, retryPendingLot } from '../../utils/db.js';
import {
  Badge,
  Card,
  EmptyState,
  ErrorState,
  LoadingBlock,
  PageHead,
  Spinner,
} from '../../components/ui.jsx';
import StatusBadge from '../../components/StatusBadge.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';
import { formatDateTime, formatNumber, photoUrl, shortId } from '../../utils/format.js';

const FILTERS = ['all', 'SYNCED', 'MATCHED', 'HANDED_OVER', 'COMPLETED', 'REJECTED'];

export default function MyLots() {
  const { t } = useTranslation();
  const { data: lots, loading, error, reload } = useFetch(() => listLots(), []);
  const { data: materials } = useFetch(() => listMaterials(), []);
  const { pending, syncing, online, authRequired, runSync, refreshPending } = useSync();
  const [localLots, setLocalLots] = useState([]);
  const [filter, setFilter] = useState('all');

  const loadLocal = async () => {
    setLocalLots(await listPendingLots());
  };

  useEffect(() => {
    loadLocal();
    const onSynced = () => {
      loadLocal();
      reload();
    };
    window.addEventListener('cc:lots-synced', onSynced);
    return () => window.removeEventListener('cc:lots-synced', onSynced);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (pending === 0) loadLocal();
  }, [pending]);

  const materialName = (id) => {
    const material = materials?.find((item) => item.id === id);
    return material ? t(`materials.${material.code}`, material.name) : '—';
  };

  const rows = [
    ...localLots.map((lot) => ({
      key: lot.clientUuid,
      local: true,
      id: `local-${lot.clientUuid}`,
      materialName: materialName(lot.materialId),
      materialCode: materials?.find((item) => item.id === lot.materialId)?.code,
      estimatedWeightKg: lot.estimatedWeightKg,
      city: lot.city,
      createdAt: lot.createdAt,
      status: lot.status === 'DEAD' ? 'DEAD' : lot.status === 'FAILED' ? 'FAILED' : 'QUEUED',
      photoPath: lot.photoPath,
      lastName: lot.lastError,
      attempts: lot.attempts || 0,
      clientUuid: lot.clientUuid,
    })),
    ...(lots || []).map((lot) => ({ ...lot, key: `lot-${lot.id}`, local: false, materialCode: lot.materialNames?.[0] })),
  ];

  const filtered = filter === 'all' ? rows : rows.filter((row) => row.status === filter);

  return (
    <>
      <PageHead
        title={t('lots.title')}
        subtitle={t('lots.subtitle')}
        actions={
          <>
            {pending > 0 ? (
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => runSync().catch(() => {})}
                disabled={syncing || !online}
              >
                {syncing ? <Spinner /> : <RefreshCw size={16} />} {t('common.pendingSync')} ({pending})
              </button>
            ) : null}
            <Link className="btn btn-primary" to="/collector/new-lot">
              <Plus size={17} /> {t('collector.newLotAction')}
            </Link>
          </>
        }
      />

      {authRequired ? (
        <div className="form-alert warn" style={{ marginBottom: 16 }}>
          <CloudOff size={16} /> {t('sync.loginRequired')}
        </div>
      ) : null}

      <div className="row" style={{ marginBottom: 16, gap: 8 }}>
        {FILTERS.map((value) => (
          <button
            key={value}
            type="button"
            className={`btn btn-sm ${filter === value ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => setFilter(value)}
          >
            {value === 'all' ? t('lots.filterAll') : t(`status.${value}`)}
          </button>
        ))}
      </div>

      {loading && !lots ? (
        <LoadingBlock label={t('common.loading')} />
      ) : error && rows.length === 0 ? (
        // When queued lots exist, show them instead of a full-page error: the
        // collector must still see what is waiting to sync.
        <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />
      ) : filtered.length === 0 ? (
        <EmptyState
          icon={<Package size={22} />}
          title={t('lots.empty')}
          text={t('lots.emptyText')}
          action={
            <Link className="btn btn-primary" to="/collector/new-lot">
              {t('collector.createFirst')}
            </Link>
          }
        />
      ) : (
        <div className="stack" style={{ gap: 10 }}>
          {filtered.map((row) => (
            <Card key={row.key} className="tight">
              <div className="row" style={{ gap: 14 }}>
                <span className="list-thumb">
                  {row.photoPath ? (
                    <img src={photoUrl(row.photoPath)} alt="" />
                  ) : (
                    <MaterialIcon code={row.materialCode} size={19} />
                  )}
                </span>

                <div className="list-main">
                  <div className="list-title">
                    {row.materialName}
                    {row.local ? (
                      <>
                        <Badge tone="amber">
                          <CloudOff size={11} /> {t('common.savedOnPhone')}
                        </Badge>
                        <StatusBadge status={row.status} />
                      </>
                    ) : (
                      <StatusBadge status={row.status} />
                    )}
                  </div>
                  <div className="list-sub">
                    {row.local ? t('common.pendingSync') : shortId(row.id)} ·{' '}
                    {formatNumber(row.estimatedWeightKg)} kg · {row.city || '—'}
                  </div>
                  {row.local && row.lastName ? (
                    <div className="tiny" style={{ color: 'var(--warn)' }}>
                      {row.lastName}
                      {row.attempts ? ` (${row.attempts})` : ''}
                    </div>
                  ) : null}
                  {row.local && (row.status === 'FAILED' || row.status === 'DEAD') ? (
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      style={{ paddingLeft: 0 }}
                      onClick={async () => {
                        await retryPendingLot(row.clientUuid);
                        await refreshPending();
                        loadLocal();
                        runSync().catch(() => {});
                      }}
                    >
                      <RefreshCw size={13} /> {t('sync.retryNow')}
                    </button>
                  ) : null}
                </div>

                <div className="list-end">
                  <div className="small muted nowrap">{formatDateTime(row.createdAt)}</div>
                  <Link
                    className="btn btn-secondary btn-sm"
                    to={`/collector/lots/${row.id}`}
                    style={{ marginTop: 6 }}
                  >
                    {t('lots.open')}
                  </Link>
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}
    </>
  );
}
