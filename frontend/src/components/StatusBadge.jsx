import { useTranslation } from 'react-i18next';

const TONES = {
  DRAFT: 'grey',
  SYNCED: 'blue',
  MATCHED: 'amber',
  HANDED_OVER: 'terracotta',
  COMPLETED: 'green',
  REJECTED: 'red',
  PENDING: 'amber',
  ACCEPTED: 'green',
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
