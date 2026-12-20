import { Navigate, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../context/AuthContext.jsx';
import { LoadingBlock } from '../components/ui.jsx';

const HOME = {
  COLLECTOR: '/collector',
  RECYCLER: '/recycler',
  ADMIN: '/admin',
};

export default function ProtectedRoute({ role, children }) {
  const { t } = useTranslation();
  const { user, token, booting } = useAuth();
  const location = useLocation();

  if (booting) {
    return <LoadingBlock label={t('auth.checkingSession')} />;
  }
  if (!token || !user) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  }
  // The server refuses normal work while a PIN change is required; the UI
  // follows the same rule so the user is never stuck on a broken screen.
  if (user.mustChangePin) {
    return <Navigate to="/change-pin" replace />;
  }
  if (role && user.role !== role) {
    return <Navigate to={HOME[user.role] || '/'} replace />;
  }
  return children;
}
