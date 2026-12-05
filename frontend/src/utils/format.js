const inr = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 2,
  minimumFractionDigits: 0,
});

const number = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 2 });

export const formatMoney = (value) => {
  const num = Number(value ?? 0);
  return Number.isFinite(num) ? inr.format(num) : '—';
};

export const formatNumber = (value, digits = 2) => {
  const num = Number(value);
  if (!Number.isFinite(num)) return '—';
  return new Intl.NumberFormat('en-IN', { maximumFractionDigits: digits }).format(num);
};

export const formatWeight = (value) => `${formatNumber(value, 2)} kg`;

export const formatPercent = (value) => `${formatNumber(value, 1)}%`;

export const formatDate = (value) => {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
};

export const formatDateTime = (value) => {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  });
};

export const initials = (name = '') =>
  name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() || '')
    .join('') || '?';

export const photoUrl = (path) => {
  if (!path) return null;
  if (/^https?:/.test(path)) return path;
  return path.startsWith('/') ? path : `/${path}`;
};

export const shortId = (id) => `#${String(id).padStart(3, '0')}`;
