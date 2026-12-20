import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Power, PowerOff } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { listUsers, setUserActive } from '../../services/admin.js';
import { useToast } from '../../context/ToastContext.jsx';
import { useAuth } from '../../context/AuthContext.jsx';
import { Badge, ErrorState, LoadingBlock, PageHead, Spinner } from '../../components/ui.jsx';
import { formatDate } from '../../utils/format.js';

const ROLE_TONE = { COLLECTOR: 'blue', RECYCLER: 'terracotta', ADMIN: 'green' };
const STATUS_TONE = {
  ACTIVE: 'green',
  VERIFIED: 'green',
  INACTIVE: 'grey',
  PENDING_VERIFICATION: 'amber',
};

const STATUS_LABEL = {
  ACTIVE: 'common.active',
  VERIFIED: 'admin.authorized',
  INACTIVE: 'common.inactive',
  PENDING_VERIFICATION: 'admin.notAuthorized',
  ANONYMISED: 'admin.statusAnonymised',
};

export default function AdminUsers() {
  const { t } = useTranslation();
  const { push } = useToast();
  const { user: currentUser } = useAuth();
  const [page, setPage] = useState(0);
  const { data, loading, error, reload } = useFetch(() => listUsers(page, 20), [page]);
  const [busyId, setBusyId] = useState(null);
  const rows = data?.items || [];
  const totalPages = data?.totalPages || 1;

  const toggle = async (row) => {
    setBusyId(row.accountId);
    try {
      await setUserActive(row.accountId, !row.active);
      push(t('admin.accountUpdated'));
      reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusyId(null);
    }
  };

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  return (
    <>
      <PageHead title={t('admin.usersTitle')} subtitle={t('admin.usersSub')} />

      <div className="table-wrap">
        <table className="data">
          <thead>
            <tr>
              <th>{t('admin.account')}</th>
              <th>{t('admin.role')}</th>
              <th>{t('common.city')}</th>
              <th>{t('admin.profileStatus')}</th>
              <th>{t('common.date')}</th>
              <th style={{ textAlign: 'right' }}>{t('common.actions')}</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.accountId}>
                <td>
                  <div className="strong small">{row.name}</div>
                  <div className="small muted nums">{row.phone}</div>
                </td>
                <td>
                  <Badge tone={ROLE_TONE[row.role] || 'grey'}>
                    {t(`auth.${String(row.role).toLowerCase()}`, row.role)}
                  </Badge>
                </td>
                <td className="small">{row.city || '—'}</td>
                <td>
                  <Badge tone={STATUS_TONE[row.approvalStatus] || 'grey'}>
                    {t(STATUS_LABEL[row.approvalStatus], row.approvalStatus)}
                  </Badge>
                </td>
                <td className="small nowrap">{formatDate(row.createdAt)}</td>
                <td>
                  <div className="row" style={{ justifyContent: 'flex-end' }}>
                    <button
                      type="button"
                      className={`btn btn-sm ${row.active ? 'btn-danger' : 'btn-secondary'}`}
                      onClick={() => toggle(row)}
                      disabled={busyId === row.accountId || row.accountId === currentUser?.accountId}
                      title={row.accountId === currentUser?.accountId ? t('common.notAvailable') : undefined}
                    >
                      {busyId === row.accountId ? (
                        <Spinner />
                      ) : row.active ? (
                        <PowerOff size={14} />
                      ) : (
                        <Power size={14} />
                      )}
                      {row.active ? t('common.deactivate') : t('common.activate')}
                    </button>
                  </div>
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
          {t('admin.accounts')}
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
  );
}
