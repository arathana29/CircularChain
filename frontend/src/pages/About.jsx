import { useTranslation } from 'react-i18next';
import { AlertTriangle, CheckCircle2, Info } from 'lucide-react';

export default function About() {
  const { t } = useTranslation();
  return (
    <article className="stack" style={{ paddingTop: 24, maxWidth: 900 }}>
      <header>
        <span className="eyebrow">{t('common.appName')}</span>
        <h1 style={{ marginTop: 8 }}>{t('about.title')}</h1>
        <p className="muted" style={{ marginTop: 12, fontSize: '1rem', maxWidth: '72ch' }}>
          {t('about.intro')}
        </p>
      </header>

      <section className="grid grid-2">
        <div className="card">
          <div className="tile-icon" style={{ marginBottom: 12 }}>
            <CheckCircle2 size={20} />
          </div>
          <h2 style={{ fontSize: '1.05rem' }}>{t('about.missionTitle')}</h2>
          <p className="muted small" style={{ marginTop: 8 }}>
            {t('about.missionText')}
          </p>
        </div>
        <div className="card">
          <div className="tile-icon" style={{ marginBottom: 12, background: 'var(--accent-soft)', color: 'var(--accent-dark)' }}>
            <Info size={20} />
          </div>
          <h2 style={{ fontSize: '1.05rem' }}>{t('about.honestyTitle')}</h2>
          <p className="muted small" style={{ marginTop: 8 }}>
            {t('about.honestyText')}
          </p>
        </div>
      </section>

      <section className="card">
        <h2 style={{ fontSize: '1.05rem' }}>{t('about.problemTitle')}</h2>
        <ul className="stack-sm" style={{ marginTop: 12, paddingLeft: 18 }}>
          {['about.problem1', 'about.problem2', 'about.problem3', 'about.problem4', 'about.problem5'].map((key) => (
            <li key={key} className="small muted">
              {t(key)}
            </li>
          ))}
        </ul>
      </section>

      <section className="card" style={{ borderColor: '#EAD7AE', background: 'var(--warn-soft)' }}>
        <div className="row" style={{ gap: 10, alignItems: 'flex-start' }}>
          <AlertTriangle size={19} style={{ color: 'var(--warn)', flex: '0 0 auto', marginTop: 2 }} />
          <div>
            <h2 style={{ fontSize: '1rem' }}>{t('about.limitTitle')}</h2>
            <p className="small" style={{ marginTop: 6, color: '#6E4B12' }}>
              {t('about.limitText')}
            </p>
          </div>
        </div>
      </section>
    </article>
  );
}
