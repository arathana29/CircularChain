import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { BadgeCheck, Check, ShieldX, ToggleLeft, ToggleRight } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import {
  approveRecycler,
  listRecyclers,
  rejectRecycler,
  updateRecycler,
} from '../../services/admin.js';
import { useToast } from '../../context/ToastContext.jsx';
import {
  Badge,
  Card,
  ConfirmDialog,
  EmptyState,
  ErrorState,
  LoadingBlock,
  PageHead,
  Spinner,
} from '../../components/ui.jsx';
import { formatDate, formatNumber } from '../../utils/format.js';

export default function AdminRecyclers() {
  const { t } = useTranslation();
  const { push } = useToast();
  const { data, loading, error, reload } = useFetch(() => listRecyclers(), []);
  const [busyId, setBusyId] = useState(null);
  const [rejectTarget, setRejectTarget] = useState(null);

  const act = async (id, action, successMessage) => {
    setBusyId(id);
    try {
      await action();
      push(successMessage);
      reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusyId(null);
    }
  };

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  const recyclers = data || [];

  return (
    <>
      <PageHead title={t('admin.recyclersTitle')} subtitle={t('admin.recyclersSub')} />

      {recyclers.length === 0 ? (
        <EmptyState title={t('admin.recyclersEmpty')} text={t('admin.verifyHint')} />
      ) : (
        <div className="table-wrap">
          <table className="data">
            <thead>
              <tr>
                <th>{t('auth.businessName')}</th>
                <th>{t('auth.authorizationNo')}</th>
                <th>{t('common.city')}</th>
                <th>{t('admin.authorized')}</th>
                <th>{t('common.reliability')}</th>
                <th>{t('common.status')}</th>
                <th style={{ textAlign: 'right' }}>{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {recyclers.map((recycler) => (
                <tr key={recycler.id}>
                  <td>
                    <div className="strong">{recycler.name}</div>
                    <div className="small muted">{recycler.phone}</div>
                    <div className="tiny muted">{formatDate(recycler.createdAt)}</div>
                  </td>
                  <td className="small">{recycler.authorizationNo}</td>
                  <td className="small">{recycler.city || '—'}</td>
                  <td>
                    {recycler.authorized ? (
                      <Badge tone="green">
                        <BadgeCheck size={12} /> {t('admin.authorized')}
                      </Badge>
                    ) : (
                      <Badge tone="amber">{t('admin.notAuthorized')}</Badge>
                    )}
                  </td>
                  <td className="nums small">{formatNumber(recycler.reliability * 100, 0)}%</td>
                  <td>
                    <Badge tone={recycler.active ? 'green' : 'grey'}>
                      {recycler.active ? t('common.activate') : t('common.deactivate')}
                    </Badge>
                  </td>
                  <td>
                    <div className="row" style={{ gap: 6, justifyContent: 'flex-end' }}>
                      {!recycler.authorized ? (
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          disabled={busyId === recycler.id}
                          onClick={() => act(recycler.id, () => approveRecycler(recycler.id), t('admin.approve'))}
                        >
                          {busyId === recycler.id ? <Spinner light /> : <Check size={14} />} {t('admin.approve')}
                        </button>
                      ) : null}
                      {recycler.authorized ? (
                        <button
                          type="button"
                          className="btn btn-danger btn-sm"
                          disabled={busyId === recycler.id}
                          onClick={() => setRejectTarget(recycler)}
                        >
                          <ShieldX size={14} /> {t('admin.reject')}
                        </button>
                      ) : null}
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={busyId === recycler.id}
                        onClick={() =>
                          act(
                            recycler.id,
                            () => updateRecycler(recycler.id, { active: !recycler.active }),
                            t('common.save')
                          )
                        }
                      >
                        {recycler.active ? <ToggleRight size={14} /> : <ToggleLeft size={14} />}
                        {recycler.active ? t('common.deactivate') : t('common.activate')}
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <p className="table-scroll-hint">{t('common.tableScroll')}</p>

      <ConfirmDialog
        open={Boolean(rejectTarget)}
        title={t('admin.reject')}
        text={`${rejectTarget?.name || ''} — ${t('admin.verifyHint')}`}
        confirmLabel={busyId ? <Spinner light /> : t('admin.reject')}
        onCancel={() => setRejectTarget(null)}
        onConfirm={() =>
          act(
            rejectTarget.id,
            () => rejectRecycler(rejectTarget.id),
            t('admin.reject')
          ).then(() => setRejectTarget(null))
        }
        busy={busyId === rejectTarget?.id}
        danger
      />
    </>
  );
}
