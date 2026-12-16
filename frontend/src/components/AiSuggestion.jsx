import { useTranslation } from 'react-i18next';
import { AlertTriangle, Check, Pencil, RefreshCw, Sparkles } from 'lucide-react';
import MaterialIcon from './MaterialIcon.jsx';
import { Spinner } from './ui.jsx';

/**
 * Shows an AI material suggestion as a suggestion only.
 *
 * The component never confirms anything by itself. The caller decides what
 * "confirm" and "correct" do. When the model is unavailable or unsure, it says
 * so and shows no made-up label.
 */
export default function AiSuggestion({
  result,
  loading = false,
  error = null,
  onRetry = null,
  onConfirm = null,
  onCorrect = null,
  busy = false,
  compact = false,
}) {
  const { t } = useTranslation();

  if (loading) {
    return (
      <div className="ai-suggestion" aria-live="polite">
        <div className="row small muted" style={{ gap: 8 }}>
          <Spinner />
          <Sparkles size={15} />
          {t('ai.analysing')}
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="ai-suggestion" aria-live="polite">
        <div className="row small" style={{ gap: 8, color: 'var(--warn-800)' }}>
          <AlertTriangle size={15} />
          <span>{error || t('ai.failed')}</span>
        </div>
        {onRetry ? (
          <button type="button" className="btn btn-ghost btn-sm" onClick={onRetry}>
            <RefreshCw size={14} /> {t('ai.retry')}
          </button>
        ) : null}
      </div>
    );
  }

  const available = result?.available !== false;
  const status = result?.status;
  const hasLabel = Boolean(result?.materialCode && result?.materialId);

  if (!available) {
    return (
      <div className="ai-suggestion" aria-live="polite">
        <div className="row small muted" style={{ gap: 8 }}>
          <AlertTriangle size={15} />
          <span>{t('ai.unavailable')}</span>
        </div>
      </div>
    );
  }

  if (!result) {
    return (
      <div className="ai-suggestion">
        <span className="small muted">{t('ai.noSuggestion')}</span>
      </div>
    );
  }

  if (!hasLabel) {
    const rejected = status === 'UNSUPPORTED_CATEGORY' || result?.rejectionReason;
    const message = rejected ? t('ai.unsupportedDetail') : t('ai.uncertain');
    return (
      <div className="ai-suggestion" aria-live="polite">
        <div className="row small" style={{ gap: 8 }}>
          <AlertTriangle size={15} />
          <span>{message}</span>
        </div>
        <div className="row" style={{ gap: 8, marginTop: 8 }}>
          {onRetry ? (
            <button type="button" className="btn btn-secondary btn-sm" onClick={onRetry} disabled={busy}>
              <RefreshCw size={14} /> {t('ai.retry')}
            </button>
          ) : null}
          {onCorrect ? (
            <button type="button" className="btn btn-ghost btn-sm" onClick={onCorrect}>
              <Pencil size={14} /> {t('ai.correct')}
            </button>
          ) : null}
        </div>
      </div>
    );
  }

  return (
    <div className="ai-suggestion" aria-live="polite">
      <div className="row" style={{ gap: 10, alignItems: 'flex-start' }}>
        <span className="tile-icon" style={{ width: 36, height: 36 }}>
          <MaterialIcon code={result.materialCode} size={18} />
        </span>
        <div className="grow">
          <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
            <span className="small muted">{t('ai.suggestion')}:</span>
            <strong>{result.materialName || result.materialCode}</strong>
          </div>
          {!compact ? <p className="tiny muted" style={{ marginTop: 6 }}>{t('ai.disclaimer')}</p> : null}
        </div>
      </div>

      <div className="row" style={{ gap: 8, marginTop: 10, flexWrap: 'wrap' }}>
        {onConfirm ? (
          <button type="button" className="btn btn-primary btn-sm" onClick={onConfirm} disabled={busy}>
            {busy ? <Spinner light /> : <Check size={14} />} {t('ai.confirm')}
          </button>
        ) : null}
        {onCorrect ? (
          <button type="button" className="btn btn-secondary btn-sm" onClick={onCorrect} disabled={busy}>
            <Pencil size={14} /> {t('ai.correct')}
          </button>
        ) : null}
        {onRetry ? (
          <button type="button" className="btn btn-ghost btn-sm" onClick={onRetry} disabled={busy}>
            <RefreshCw size={14} /> {t('ai.retry')}
          </button>
        ) : null}
      </div>
      {result.modelVersion ? (
        <div className="tiny muted" style={{ marginTop: 6 }}>
          {t('ai.modelVersion')}: {result.modelVersion}
        </div>
      ) : null}
    </div>
  );
}
