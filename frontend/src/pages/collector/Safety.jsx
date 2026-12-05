import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  AlertOctagon,
  BatteryCharging,
  Droplets,
  Flame,
  Hand,
  ShieldCheck,
  Square,
  Volume2,
  Wrench,
} from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { listMaterials } from '../../services/materials.js';
import { Badge, Card, LoadingBlock, PageHead } from '../../components/ui.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';

const ICONS = [<BatteryCharging size={17} />, <Hand size={17} />, <Wrench size={17} />, <Flame size={17} />, <Droplets size={17} />, <ShieldCheck size={17} />];

export default function Safety() {
  const { t, i18n } = useTranslation();
  const { data: materials, loading } = useFetch(() => listMaterials(), []);
  const [speaking, setSpeaking] = useState(false);
  const [notice, setNotice] = useState(null);

  const rules = [
    'safety.rule1',
    'safety.rule2',
    'safety.rule3',
    'safety.rule4',
    'safety.rule5',
    'safety.rule6',
  ];

  useEffect(() => {
    return () => {
      if ('speechSynthesis' in window) window.speechSynthesis.cancel();
    };
  }, []);

  useEffect(() => {
    if ('speechSynthesis' in window && speaking) {
      window.speechSynthesis.cancel();
      setSpeaking(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [i18n.resolvedLanguage]);

  const stop = () => {
    if ('speechSynthesis' in window) window.speechSynthesis.cancel();
    setSpeaking(false);
  };

  const speak = () => {
    if (!('speechSynthesis' in window)) {
      setNotice(t('safety.speechUnsupported'));
      return;
    }
    setNotice(null);
    const lang = i18n.resolvedLanguage === 'ta' ? 'ta-IN' : 'en-IN';
    const text = [
      t('safety.batteryTitle'),
      t('safety.batteryIntro'),
      ...rules.map((key) => t(key)),
      t('safety.emergencyText'),
    ].join('. ');

    const utterance = new SpeechSynthesisUtterance(text);
    utterance.lang = lang;
    utterance.rate = 0.95;

    const voices = window.speechSynthesis.getVoices();
    const match =
      voices.find((voice) => voice.lang === lang) ||
      voices.find((voice) => voice.lang?.toLowerCase().startsWith(lang.slice(0, 2)));

    if (!match && i18n.resolvedLanguage === 'ta') {
      setNotice(t('safety.speakingUnavailable'));
      return;
    }
    if (match) utterance.voice = match;

    utterance.onend = () => setSpeaking(false);
    utterance.onerror = () => {
      setSpeaking(false);
      setNotice(t('safety.speakingUnavailable'));
    };

    window.speechSynthesis.cancel();
    window.speechSynthesis.speak(utterance);
    setSpeaking(true);
  };

  const hazardous = (materials || []).filter((material) => material.hazardous);

  return (
    <>
      <PageHead title={t('safety.title')} subtitle={t('safety.subtitle')} />

      <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 1.4fr) minmax(280px, 1fr)', alignItems: 'start' }}>
        <Card>
          <div className="row" style={{ gap: 12, marginBottom: 12 }}>
            <span className="tile-icon" style={{ background: 'var(--accent-soft)', color: 'var(--accent-dark)', width: 46, height: 46 }}>
              <BatteryCharging size={22} />
            </span>
            <div className="grow">
              <h2 style={{ fontSize: '1.2rem' }}>{t('safety.batteryTitle')}</h2>
              <Badge tone="amber">
                <AlertOctagon size={12} /> {t('safety.hazardBadge')}
              </Badge>
            </div>
            <button type="button" className={`btn ${speaking ? 'btn-secondary' : 'btn-primary'}`} onClick={speaking ? stop : speak}>
              {speaking ? <Square size={15} /> : <Volume2 size={17} />}
              {speaking ? t('safety.stop') : t('safety.readAloud')}
            </button>
          </div>

          <p style={{ color: 'var(--text-soft)' }}>{t('safety.batteryIntro')}</p>

          {notice ? (
            <div className="form-alert warn" style={{ marginTop: 12 }} role="status">
              {notice}
            </div>
          ) : null}

          <ul className="stack" style={{ listStyle: 'none', padding: 0, marginTop: 16, gap: 10 }}>
            {rules.map((key, index) => (
              <li key={key} className="row" style={{ gap: 12, alignItems: 'flex-start' }}>
                <span className="tile-icon" style={{ width: 34, height: 34 }}>
                  {ICONS[index]}
                </span>
                <span className="small" style={{ paddingTop: 6 }}>
                  {t(key)}
                </span>
              </li>
            ))}
          </ul>

          <div className="grid grid-2" style={{ marginTop: 18 }}>
            <div className="card flat tight" style={{ background: 'var(--green-50)', borderColor: 'var(--green-200)' }}>
              <div className="small strong">{t('safety.ppeTitle')}</div>
              <p className="small muted" style={{ marginTop: 4 }}>
                {t('safety.ppeText')}
              </p>
            </div>
            <div className="card flat tight" style={{ background: 'var(--danger-soft)', borderColor: '#F0CFC9' }}>
              <div className="small strong" style={{ color: 'var(--danger)' }}>
                {t('safety.emergencyTitle')}
              </div>
              <p className="small" style={{ marginTop: 4, color: '#7B342B' }}>
                {t('safety.emergencyText')}
              </p>
            </div>
          </div>
        </Card>

        <Card>
          <div className="card-title" style={{ marginBottom: 10 }}>
            {t('nav.materials')}
          </div>
          {loading ? (
            <LoadingBlock />
          ) : (
            <div className="stack" style={{ gap: 12 }}>
              {hazardous.map((material) => (
                <div key={material.id} className="stack-sm">
                  <div className="row" style={{ gap: 9 }}>
                    <span className="tile-icon" style={{ width: 32, height: 32 }}>
                      <MaterialIcon code={material.code} size={16} />
                    </span>
                    <span className="strong small">{t(`materials.${material.code}`, material.name)}</span>
                    <Badge tone="amber" className="nowrap">
                      {t('safety.hazardBadge')}
                    </Badge>
                  </div>
                  <p className="small muted">{material.safetyNote}</p>
                  <hr className="divider" />
                </div>
              ))}
              {hazardous.length === 0 ? <span className="small muted">{t('common.noData')}</span> : null}
            </div>
          )}
        </Card>
      </div>
    </>
  );
}
