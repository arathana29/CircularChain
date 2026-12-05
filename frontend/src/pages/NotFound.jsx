import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Compass } from 'lucide-react';

export default function NotFound() {
  const { t } = useTranslation();
  return (
    <div className="public" style={{ display: 'grid', placeItems: 'center', padding: 24 }}>
      <div className="empty" style={{ maxWidth: 460, borderStyle: 'solid' }}>
        <div className="empty-icon">
          <Compass size={24} />
        </div>
        <h1 style={{ fontSize: '1.6rem' }}>404</h1>
        <p>{t('errors.notFound')}</p>
        <Link className="btn btn-primary" to="/">
          {t('common.appName')}
        </Link>
      </div>
    </div>
  );
}
