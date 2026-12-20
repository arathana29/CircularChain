import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { AlertTriangle, Plus } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { createPrice, listMaterials, listPrices } from '../../services/admin.js';
import { useToast } from '../../context/ToastContext.jsx';
import {
  Badge,
  Card,
  ErrorState,
  Field,
  LoadingBlock,
  PageHead,
  Spinner,
} from '../../components/ui.jsx';
import { formatDate, formatMoney } from '../../utils/format.js';

export default function AdminPrices() {
  const { t } = useTranslation();
  const { push } = useToast();
  const { data: materials } = useFetch(() => listMaterials(), []);
  const { data, loading, error, reload } = useFetch(() => listPrices(), []);
  const [form, setForm] = useState({
    materialId: '',
    pricePerKg: '',
    location: 'Coimbatore',
    kind: 'SOURCED',
    source: '',
    sourceDate: new Date().toISOString().slice(0, 10),
  });
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState(null);

  const submit = async (event) => {
    event.preventDefault();
    setFormError(null);
    if (!form.materialId) return setFormError(t('price.pickMaterial'));
    const pricePerKg = Number(form.pricePerKg);
    if (!Number.isFinite(pricePerKg) || pricePerKg <= 0) return setFormError(t('admin.priceValueError'));
    if (!form.location.trim()) return setFormError(t('admin.priceLocationError'));
    if (!form.source.trim()) return setFormError(t('admin.priceSourceError'));
    if (!form.sourceDate || form.sourceDate > new Date().toISOString().slice(0, 10)) {
      return setFormError(t('admin.priceDateError'));
    }
    setBusy(true);
    try {
      await createPrice({
        materialId: Number(form.materialId),
        pricePerKg: Number(form.pricePerKg),
        location: form.location,
        kind: form.kind,
        source: form.source.trim(),
        sourceDate: form.sourceDate,
      });
      push(t('admin.priceSaved'));
      setForm({ ...form, pricePerKg: '', source: '' });
      reload();
    } catch (err) {
      setFormError(err.message || t('common.somethingWentWrong'));
    } finally {
      setBusy(false);
    }
  };

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  const records = data?.records || [];

  return (
    <>
      <PageHead
        title={t('admin.pricesTitle')}
        subtitle={t('admin.pricesSub')}
        actions={
          <div className="row" style={{ gap: 8 }}>
            <Badge tone="green">{data?.sourcedCount ?? 0} {t('admin.sourced')}</Badge>
            <Badge tone="amber">{data?.simulatedCount ?? 0} {t('admin.simulated')}</Badge>
          </div>
        }
      />

      <div className="split reverse">
        <Card>
          <div className="card-title" style={{ marginBottom: 12 }}>
            {t('admin.addPrice')}
          </div>
          <form className="form" onSubmit={submit} noValidate>
            {formError ? <div className="form-alert error">{formError}</div> : null}

            <Field label={t('price.material')}>
              <select
                className="select"
                value={form.materialId}
                onChange={(event) => setForm({ ...form, materialId: event.target.value })}
                required
              >
                <option value="">—</option>
                {(materials || []).map((material) => (
                  <option key={material.id} value={material.id}>
                    {t(`materials.${material.code}`, material.name)}
                  </option>
                ))}
              </select>
            </Field>

            <div className="input-grid">
              <Field label={t('admin.priceValue')}>
                <input
                  className="input"
                  type="number"
                  min="0.01"
                  step="0.01"
                  value={form.pricePerKg}
                  onChange={(event) => setForm({ ...form, pricePerKg: event.target.value })}
                  required
                />
              </Field>
              <Field label={t('admin.priceLocation')}>
                <input
                  className="input"
                  value={form.location}
                  onChange={(event) => setForm({ ...form, location: event.target.value })}
                  maxLength={160}
                  required
                />
              </Field>
            </div>

            <Field label={t('admin.priceKind')}>
              <select
                className="select"
                value={form.kind}
                onChange={(event) => setForm({ ...form, kind: event.target.value })}
              >
                <option value="SOURCED">{t('admin.kindSourced')}</option>
                <option value="SIMULATED">{t('admin.kindSimulated')}</option>
              </select>
            </Field>

            {form.kind === 'SIMULATED' ? (
              <div className="form-alert warn">
                <AlertTriangle size={16} />
                {t('admin.simulatedWarning')}
              </div>
            ) : null}

            <Field label={t('admin.priceSource')} hint={t('admin.priceSourceHint')}>
              <input
                className="input"
                value={form.source}
                onChange={(event) => setForm({ ...form, source: event.target.value })}
                maxLength={200}
                required
              />
            </Field>

            <Field label={t('admin.priceDate')}>
              <input
                className="input"
                type="date"
                value={form.sourceDate}
                max={new Date().toISOString().slice(0, 10)}
                onChange={(event) => setForm({ ...form, sourceDate: event.target.value })}
                required
              />
            </Field>

            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? <Spinner light /> : <Plus size={17} />} {t('common.add')}
            </button>
          </form>
        </Card>

        <div className="table-wrap">
          <table className="data">
            <thead>
              <tr>
                <th>{t('lots.material')}</th>
                <th>{t('common.amount')}</th>
                <th>{t('common.city')}</th>
                <th>{t('admin.priceKind')}</th>
                <th>{t('common.source')}</th>
                <th>{t('common.date')}</th>
              </tr>
            </thead>
            <tbody>
              {records.map((record) => (
                <tr key={record.id}>
                  <td className="strong small">
                    {t(`materials.${record.materialCode}`, record.materialName)}
                  </td>
                  <td className="nums small">{formatMoney(record.pricePerKg)}</td>
                  <td className="small">{record.location}</td>
                  <td>
                    <Badge tone={record.kind === 'SOURCED' ? 'green' : 'amber'}>
                      {record.kind === 'SOURCED' ? t('admin.sourced') : t('admin.simulated')}
                    </Badge>
                  </td>
                  <td className="tiny muted" style={{ maxWidth: 220 }}>
                    {record.source}
                  </td>
                  <td className="small nowrap">{formatDate(record.sourceDate)}</td>
                </tr>
              ))}
              {records.length === 0 ? (
                <tr>
                  <td colSpan={6} className="center muted small" style={{ padding: 28 }}>
                    {t('common.noData')}
                  </td>
                </tr>
              ) : null}
            </tbody>
          </table>
        </div>
        <p className="table-scroll-hint">{t('common.tableScroll')}</p>
      </div>
    </>
  );
}
