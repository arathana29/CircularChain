import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import { ArrowRight, BatteryCharging, Building2, UserRound, WifiOff } from 'lucide-react';

export default function HowItWorks() {
  const { t } = useTranslation();

  const roles = [
    {
      icon: <UserRound size={20} />,
      title: t('auth.collector'),
      points: [
        t('landing.step1'),
        t('landing.step2'),
        t('landing.step3'),
        t('landing.step4'),
      ],
    },
    {
      icon: <Building2 size={20} />,
      title: t('auth.recycler'),
      points: [
        'Register your business with its authorisation number.',
        'An administrator verifies you before collectors can find you.',
        'Publish a buying price per material and your minimum quantity.',
        'Accept an assigned lot, then confirm the actual weight and final price.',
      ],
    },
    {
      icon: <BatteryCharging size={20} />,
      title: t('nav.safety'),
      points: [
        'Hazardous materials are flagged on the material itself.',
        'Battery guidance can be read aloud in your language.',
        'Never burn cable or puncture a battery.',
      ],
    },
  ];

  return (
    <article className="stack" style={{ paddingTop: 24, maxWidth: 980 }}>
      <header>
        <span className="eyebrow">{t('common.appName')}</span>
        <h1 style={{ marginTop: 8 }}>{t('landing.howTitle')}</h1>
        <p className="muted" style={{ marginTop: 10, maxWidth: '66ch' }}>
          {t('about.missionText')}
        </p>
      </header>

      <div className="grid grid-3">
        {roles.map((role) => (
          <section className="card" key={role.title}>
            <div className="tile-icon" style={{ marginBottom: 12 }}>
              {role.icon}
            </div>
            <h2 style={{ fontSize: '1rem' }}>{role.title}</h2>
            <ul className="stack-sm" style={{ marginTop: 10, paddingLeft: 16 }}>
              {role.points.map((point) => (
                <li key={point} className="small muted">
                  {point}
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>

      <section className="card" style={{ background: 'var(--green-50)', borderColor: 'var(--green-200)' }}>
        <div className="row" style={{ gap: 12, alignItems: 'flex-start' }}>
          <WifiOff size={20} style={{ color: 'var(--green-700)', flex: '0 0 auto' }} />
          <div>
            <h2 style={{ fontSize: '1rem' }}>Offline capture</h2>
            <p className="small" style={{ marginTop: 6 }}>
              A collector can create a lot with no signal. The lot is stored in the phone's
              IndexedDB with a UUID generated on the device, then synchronised when the network
              returns. Market prices and recycler matching need connectivity because they depend on
              current data.
            </p>
          </div>
        </div>
      </section>

      <div className="row">
        <Link className="btn btn-primary" to="/register/collector">
          {t('landing.ctaCollector')} <ArrowRight size={17} />
        </Link>
        <Link className="btn btn-secondary" to="/login">
          {t('landing.ctaLogin')}
        </Link>
      </div>
    </article>
  );
}
