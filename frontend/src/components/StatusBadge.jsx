import { useTranslation } from 'react-i18next';

const TONES = {
  DRAFT: 'grey',
  SYNCED: 'blue',
  MATCHED: 'amber',
  HANDED_OVER: 'terracotta',
  PENDING_CONFIRMATION: 'amber',
  COMPLETED: 'green',
  REJECTED: 'red',
  DISPUTED: 'red',
  PENDING: 'amber',
  ACCEPTED: 'green',
  FAILED: 'red',
  PAID: 'green',
  QUEUED: 'amber',
  DEAD: 'red',
  SUGGESTED: 'grey',
  NEEDS_REVIEW: 'amber',
};

export default function StatusBadge({ status }) {
  const { t } = useTranslation();
  if (!status) return null;
  return (
    <span className={`badge badge-${TONES[status] || 'grey'}`}>
      <span className="dot" />
      {t(`status.${status}`, status)}
    </span>
  );
}
