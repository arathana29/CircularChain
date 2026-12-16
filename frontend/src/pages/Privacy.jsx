import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Download, ShieldCheck, Trash2 } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { Card, ConfirmDialog, PageHead, Spinner } from '../components/ui.jsx';
import { downloadMyData, requestErasure } from '../services/privacy.js';

const SECTIONS = [
  'whatWeCollect',
  'why',
  'phoneSharing',
  'locationPhotos',
  'retention',
  'rights',
  'export',
  'closure',
  'grievance',
  'legal',
];

export default function Privacy() {
  const { t } = useTranslation();
  const { token } = useAuth();
  const { push } = useToast();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);

  const exportData = async () => {
    setBusy(true);
    try {
      await downloadMyData();
      push(t('privacy.exportDone'));
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const erase = async () => {
    setBusy(true);
    try {
      const result = await requestErasure();
      push(result?.note || t('privacy.erasureDone'), 'warn');
      setOpen(false);
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div style={{ padding: '32px 0 64px' }}>
      <div className="container" style={{ maxWidth: 820 }}>
        <PageHead
          title={t('privacy.noticeTitle')}
          subtitle={t('privacy.versionNote')}
          actions={
            <Link className="btn btn-secondary btn-sm" to="/">
              {t('common.back')}
            </Link>
          }
        />

        <Card style={{ marginBottom: 18 }}>
          <div className="row small" style={{ gap: 8 }}>
            <ShieldCheck size={17} />
            <strong>{t('privacy.draftBadge')}</strong>
          </div>
          <p className="small muted" style={{ marginTop: 8 }}>
            {t('privacy.draftText')}
          </p>
        </Card>

        <Card>
          {SECTIONS.map((section) => (
            <section key={section} style={{ marginBottom: 20 }}>
              <h3 style={{ fontSize: '1.05rem', marginBottom: 6 }}>{t(`privacy.${section}Title`)}</h3>
              <p className="small" style={{ lineHeight: 1.7 }}>{t(`privacy.${section}Text`)}</p>
            </section>
          ))}

          <p className="small muted" style={{ marginTop: 8 }}>
            {t('privacy.contactText')}
          </p>
        </Card>

        {token ? (
          <Card style={{ marginTop: 18 }}>
            <div className="card-title" style={{ marginBottom: 10 }}>{t('privacy.yourDataTitle')}</div>
            <p className="small muted" style={{ marginBottom: 12 }}>{t('privacy.yourDataText')}</p>
            <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
              <button type="button" className="btn btn-secondary" onClick={exportData} disabled={busy}>
                {busy ? <Spinner /> : <Download size={16} />} {t('privacy.exportBtn')}
              </button>
              <button type="button" className="btn btn-danger" onClick={() => setOpen(true)} disabled={busy}>
                <Trash2 size={16} /> {t('privacy.erasureBtn')}
              </button>
            </div>
          </Card>
        ) : null}
      </div>

      <ConfirmDialog
        open={open}
        title={t('privacy.erasureBtn')}
        text={t('privacy.erasureHint')}
        confirmLabel={busy ? <Spinner light /> : t('privacy.erasureBtn')}
        onCancel={() => setOpen(false)}
        onConfirm={erase}
        busy={busy}
        danger
      />
    </div>
  );
}
