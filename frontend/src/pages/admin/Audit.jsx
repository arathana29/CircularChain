import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ScrollText } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { listAudit } from '../../services/admin.js';
import {
  Badge,
  EmptyState,
  ErrorState,
  LoadingBlock,
  PageHead,
} from '../../components/ui.jsx';
import { formatDateTime, shortId } from '../../utils/format.js';
import { redactSensitiveText } from '../../utils/audit.js';

export default function AdminAudit() {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const { data, loading, error, reload } = useFetch(() => listAudit(page, 20), [page]);
  const rows = data?.items || [];
  const totalPages = data?.totalPages || 1;

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  return (
    <>
      <PageHead title={t('admin.auditTitle')} subtitle={t('admin.auditSub')} />

      {rows.length === 0 ? (
        <EmptyState icon={<ScrollText size={22} />} title={t('admin.auditEmpty')} text={t('admin.auditEmptyText')} />
      ) : (
        <>
          <div className="table-wrap">
            <table className="data">
              <thead>
                <tr>
                  <th>{t('admin.auditWhen')}</th>
                  <th>{t('admin.auditAction')}</th>
                  <th>{t('admin.auditActor')}</th>
                  <th>{t('admin.auditTarget')}</th>
                  <th>{t('admin.auditRequest')}</th>
                  <th>{t('admin.auditDetails')}</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((event) => (
                  <tr key={event.id}>
                    <td className="small nowrap">{formatDateTime(event.createdAt)}</td>
                    <td>
                      <Badge tone="green">{event.action}</Badge>
                    </td>
                    <td className="small">
                      <div>{event.actorRole || '—'}</div>
                      <div className="muted nums">{event.actorPhone || '—'}</div>
                    </td>
                    <td className="small">
                      <div>{event.entityType || '—'}</div>
                      <div className="muted nums">
                        {event.entityId ? shortId(event.entityId) : '—'}
                      </div>
                    </td>
                    <td className="tiny muted" style={{ maxWidth: 150, overflowWrap: 'anywhere' }}>
                      {event.requestId || '—'}
                    </td>
                    <td className="small" style={{ maxWidth: 300, overflowWrap: 'anywhere' }}>
                      {redactSensitiveText(event.metadata) || '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="table-scroll-hint">{t('common.tableScroll')}</p>

          <div className="row-between" style={{ marginTop: 12 }}>
            <span className="small muted">
              {t('common.pageOf', { page: page + 1, total: totalPages })} · {data?.totalItems ?? 0}{' '}
              {t('admin.auditEvents')}
            </span>
            <div className="row" style={{ gap: 8 }}>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={page === 0}
                onClick={() => setPage((value) => Math.max(0, value - 1))}
              >
                {t('common.previous')}
              </button>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage((value) => value + 1)}
              >
                {t('common.next')}
              </button>
            </div>
          </div>
        </>
      )}
    </>
  );
}
