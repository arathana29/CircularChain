import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { CircleDollarSign, Save, ShieldAlert } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { listMaterials } from '../../services/materials.js';
import { getProfile, updateMaterials } from '../../services/recycler.js';
import { useToast } from '../../context/ToastContext.jsx';
import {
  Badge,
  Card,
  Field,
  LoadingBlock,
  PageHead,
  Spinner,
} from '../../components/ui.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';

export default function RecyclerPrices() {
  const { t } = useTranslation();
  const { push } = useToast();
  const { data: materials } = useFetch(() => listMaterials(), []);
  const { data: profile, loading } = useFetch(() => getProfile(), []);
  const [rows, setRows] = useState([]);
  const [minQty, setMinQty] = useState('0');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!materials || !profile) return;
    setMinQty(String(profile.minQuantityKg ?? 0));
    setRows(
      materials.map((material) => {
        const existing = profile.materialPrices?.find((item) => item.materialId === material.id);
        return {
          materialId: material.id,
          code: material.code,
          name: material.name,
          selected: Boolean(existing),
          price: existing?.pricePerKg != null ? String(existing.pricePerKg) : '',
        };
      })
    );
  }, [materials, profile]);

  if (loading) return <LoadingBlock label={t('common.loading')} />;

  const toggle = (id) =>
    setRows((prev) => prev.map((row) => (row.materialId === id ? { ...row, selected: !row.selected } : row)));

  const setPrice = (id, value) =>
    setRows((prev) => prev.map((row) => (row.materialId === id ? { ...row, price: value } : row)));

  const save = async () => {
    const selected = rows.filter((row) => row.selected && Number(row.price) > 0);
    if (selected.length === 0) {
      push(t('recycler.pricesError'), 'warn');
      return;
    }
    setBusy(true);
    try {
      await updateMaterials(
        selected.map((row) => ({ materialId: row.materialId, pricePerKg: Number(row.price) })),
        Number(minQty) || 0
      );
      push(t('recycler.pricesSaved'));
      window.location.reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHead title={t('recycler.pricesTitle')} subtitle={t('recycler.pricesSub')} />

      {!profile?.authorized ? (
        <div className="form-alert warn" style={{ marginBottom: 16 }}>
          <ShieldAlert size={17} />
          <span>{t('auth.pendingText')}</span>
        </div>
      ) : null}

      <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 1.4fr) minmax(280px, 1fr)', alignItems: 'start' }}>
        <Card>
          <div className="card-title" style={{ marginBottom: 12 }}>
            {t('nav.materials')}
          </div>
          <div className="stack" style={{ gap: 10 }}>
            {rows.map((row) => (
              <div
                key={row.materialId}
                className={`material-option ${row.selected ? 'selected' : ''}`}
                style={{ cursor: 'default', flexWrap: 'wrap' }}
              >
                <button
                  type="button"
                  className={`icon-btn ${row.selected ? '' : ''}`}
                  aria-pressed={row.selected}
                  onClick={() => toggle(row.materialId)}
                  style={{
                    background: row.selected ? 'var(--green-600)' : 'var(--surface)',
                    color: row.selected ? '#fff' : 'var(--muted)',
                    borderColor: row.selected ? 'var(--green-600)' : 'var(--border-strong)',
                  }}
                >
                  {row.selected ? '✓' : ''}
                </button>
                <span className="tile-icon" style={{ width: 34, height: 34 }}>
                  <MaterialIcon code={row.code} size={17} />
                </span>
                <span className="grow" style={{ minWidth: 96 }}>
                  <span className="name">{t(`materials.${row.code}`, row.name)}</span>
                </span>
                <span className="row" style={{ gap: 6 }}>
                  <span className="small muted">₹</span>
                  <input
                    className="input"
                    type="number"
                    min="0.01"
                    step="0.01"
                    inputMode="decimal"
                    placeholder="0.00"
                    value={row.price}
                    onChange={(event) => setPrice(row.materialId, event.target.value)}
                    disabled={!row.selected}
                    style={{ width: 110 }}
                  />
                  <span className="small muted">/kg</span>
                </span>
              </div>
            ))}
          </div>
          {rows.some((row) => row.selected) ? null : (
            <p className="field-hint" style={{ marginTop: 8 }}>
              {t('recycler.pricesSub')}
            </p>
          )}
        </Card>

        <Card>
          <div className="card-title">{t('recycler.minQty')}</div>
          <Field label={`${t('recycler.minQty')}`} hint={t('recycler.minQtyHint')}>
            <input
              className="input"
              type="number"
              min="0"
              step="0.5"
              value={minQty}
              onChange={(event) => setMinQty(event.target.value)}
            />
          </Field>

          <div className="row" style={{ gap: 8, marginTop: 16 }}>
            <Badge tone="green">{profile?.materialPrices?.length || 0} {t('nav.materials')}</Badge>
            {profile?.authorized ? <Badge tone="green">{t('admin.authorized')}</Badge> : <Badge tone="amber">{t('admin.notAuthorized')}</Badge>}
          </div>

          <button type="button" className="btn btn-primary btn-block" style={{ marginTop: 16 }} onClick={save} disabled={busy}>
            {busy ? <Spinner light /> : <Save size={17} />} {t('recycler.savePrices')}
          </button>

          <p className="field-hint" style={{ marginTop: 10 }}>
            <CircleDollarSign size={13} style={{ verticalAlign: -2 }} /> {t('admin.simulatedWarning')}
          </p>
        </Card>
      </div>
    </>
  );
}
