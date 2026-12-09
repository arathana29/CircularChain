import { useEffect, useRef } from 'react';
import { AlertTriangle, Inbox, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';

export function Card({ children, className = '', ...rest }) {
  return (
    <div className={`card ${className}`} {...rest}>
      {children}
    </div>
  );
}

export function SectionHead({ title, action }) {
  return (
    <div className="section-head">
      <h2>{title}</h2>
      {action}
    </div>
  );
}

export function PageHead({ title, subtitle, actions }) {
  return (
    <div className="page-head">
      <div>
        <h1>{title}</h1>
        {subtitle ? <p>{subtitle}</p> : null}
      </div>
      {actions ? <div className="row">{actions}</div> : null}
    </div>
  );
}

export function Stat({ label, value, note, icon, accent = false }) {
  return (
    <div className={`stat ${accent ? 'accent' : ''}`}>
      <div className="stat-label">
        {icon}
        <span>{label}</span>
      </div>
      <div className="stat-value">{value}</div>
      {note ? <div className="stat-note">{note}</div> : null}
    </div>
  );
}

export function Badge({ children, tone = 'grey', className = '' }) {
  return <span className={`badge badge-${tone} ${className}`}>{children}</span>;
}

export function Field({ label, error, hint, children, htmlFor }) {
  return (
    <div className="field">
      {label ? <label htmlFor={htmlFor}>{label}</label> : null}
      {children}
      {error ? <span className="field-error">{error}</span> : null}
      {!error && hint ? <span className="field-hint">{hint}</span> : null}
    </div>
  );
}

export function Spinner({ light = false }) {
  return <span className={`spinner ${light ? 'light' : ''}`} aria-hidden="true" />;
}

export function LoadingBlock({ label }) {
  const { t } = useTranslation();
  return (
    <div className="loading-block" role="status" aria-live="polite">
      <Spinner />
      <span>{label || t('common.loading')}</span>
    </div>
  );
}

export function EmptyState({ icon, title, text, action }) {
  return (
    <div className="empty">
      <div className="empty-icon">{icon || <Inbox size={22} />}</div>
      {title ? <h3>{title}</h3> : null}
      {text ? <p>{text}</p> : null}
      {action}
    </div>
  );
}

export function ErrorState({ message, onRetry, retryLabel }) {
  const { t } = useTranslation();
  return (
    <div className="form-alert error" role="alert">
      <AlertTriangle size={17} />
      <div className="grow">
        <div>{message}</div>
        {onRetry ? (
          <button type="button" className="btn btn-sm btn-secondary" style={{ marginTop: 8 }} onClick={onRetry}>
            {retryLabel || t('common.retry')}
          </button>
        ) : null}
      </div>
    </div>
  );
}

export function Modal({ open, onClose, title, children, wide = false }) {
  const { t } = useTranslation();
  const ref = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    const previous = document.activeElement;
    const onKey = (event) => {
      if (event.key === 'Escape') onClose?.();
    };
    document.addEventListener('keydown', onKey);
    ref.current?.focus();
    return () => {
      document.removeEventListener('keydown', onKey);
      if (previous && typeof previous.focus === 'function') previous.focus();
    };
  }, [open, onClose]);

  if (!open) return null;
  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label={title}
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onClose?.();
      }}
    >
      <div className={`modal ${wide ? 'wide' : ''}`} ref={ref} tabIndex={-1}>
        <div className="modal-head">
          <h2>{title}</h2>
          <button type="button" className="icon-btn" onClick={onClose} aria-label={t('common.close')}>
            <X size={18} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function ConfirmDialog({ open, title, text, confirmLabel, cancelLabel, onConfirm, onCancel, busy, danger }) {
  const { t } = useTranslation();
  return (
    <Modal open={open} onClose={onCancel} title={title}>
      <p className="muted">{text}</p>
      <div className="modal-actions">
        <button type="button" className="btn btn-secondary" onClick={onCancel}>
          {cancelLabel || t('common.cancel')}
        </button>
        <button
          type="button"
          className={`btn ${danger ? 'btn-danger' : 'btn-primary'}`}
          onClick={onConfirm}
          disabled={busy}
        >
          {busy ? <Spinner light /> : null}
          {confirmLabel}
        </button>
      </div>
    </Modal>
  );
}
