import { useTranslation } from 'react-i18next';
import { Languages } from 'lucide-react';
import { LANGUAGES } from '../i18n';

export default function LanguageSwitcher({ compact = false }) {
  const { i18n, t } = useTranslation();
  return (
    <label className={compact ? 'row' : 'field'} style={compact ? { gap: 6 } : undefined}>
      {!compact ? <span className="label">{t('common.language')}</span> : <Languages size={17} className="muted" />}
      <select
        className={compact ? 'select' : 'select'}
        style={compact ? { width: 'auto', padding: '7px 30px 7px 10px', fontSize: '0.82rem' } : undefined}
        value={i18n.resolvedLanguage}
        onChange={(event) => i18n.changeLanguage(event.target.value)}
        aria-label={t('common.language')}
      >
        {LANGUAGES.map((language) => (
          <option key={language.code} value={language.code}>
            {language.label}
          </option>
        ))}
      </select>
    </label>
  );
}
