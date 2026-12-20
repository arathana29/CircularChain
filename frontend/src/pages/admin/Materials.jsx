import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pencil, Plus, ShieldAlert } from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { createMaterial, listMaterials, updateMaterial } from '../../services/admin.js';
import { useToast } from '../../context/ToastContext.jsx';
import {
  Badge,
  Card,
  ErrorState,
  Field,
  LoadingBlock,
  Modal,
  PageHead,
  Spinner,
} from '../../components/ui.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';

const EMPTY = {
  code: '',
  name: '',
  description: '',
  icon: '',
  hazardous: false,
  safetyNote: '',
  active: true,
};

export default function AdminMaterials() {
  const { t } = useTranslation();
  const { push } = useToast();
  const { data, loading, error, reload } = useFetch(() => listMaterials(), []);
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY);
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY);
    setFormError(null);
    setOpen(true);
  };

  const openEdit = (material) => {
    setEditing(material);
    setForm({
      code: material.code,
      name: material.name,
      description: material.description || '',
      icon: material.icon || '',
      hazardous: material.hazardous,
      safetyNote: material.safetyNote || '',
      active: material.active,
    });
    setFormError(null);
    setOpen(true);
  };

  const save = async (event) => {
    event.preventDefault();
    setFormError(null);
    if (!form.code.trim() || !form.name.trim()) {
      setFormError(t('admin.materialRequiredError'));
      return;
    }
    setBusy(true);
    try {
      if (editing) {
        await updateMaterial(editing.id, {
          name: form.name,
          description: form.description,
          icon: form.icon,
          hazardous: form.hazardous,
          safetyNote: form.safetyNote,
          active: form.active,
        });
      } else {
        await createMaterial({
          code: form.code.toUpperCase(),
          name: form.name,
          description: form.description,
          icon: form.icon,
          hazardous: form.hazardous,
          safetyNote: form.safetyNote,
          active: form.active,
        });
      }
      push(t('common.save'));
      setOpen(false);
      reload();
    } catch (err) {
      setFormError(err.message || t('common.somethingWentWrong'));
    } finally {
      setBusy(false);
    }
  };

  const toggleActive = async (material) => {
    try {
      await updateMaterial(material.id, { active: !material.active });
      push(t('common.save'));
      reload();
    } catch (err) {
      push(err.message || t('common.somethingWentWrong'), 'error');
    }
  };

  if (loading) return <LoadingBlock label={t('common.loading')} />;
  if (error) return <ErrorState message={error.message} onRetry={reload} retryLabel={t('common.retry')} />;

  return (
    <>
      <PageHead
        title={t('admin.materialsTitle')}
        subtitle={t('admin.materialsSub')}
        actions={
          <button type="button" className="btn btn-primary" onClick={openCreate}>
            <Plus size={17} /> {t('admin.addMaterial')}
          </button>
        }
      />

      <div className="table-wrap">
        <table className="data">
          <thead>
            <tr>
              <th>{t('admin.materialName')}</th>
              <th>{t('admin.materialCode')}</th>
              <th>{t('admin.hazardous')}</th>
              <th>{t('admin.active')}</th>
              <th style={{ textAlign: 'right' }}>{t('common.actions')}</th>
            </tr>
          </thead>
          <tbody>
            {(data || []).map((material) => (
              <tr key={material.id}>
                <td>
                  <div className="row" style={{ gap: 8 }}>
                    <span className="tile-icon" style={{ width: 30, height: 30 }}>
                      <MaterialIcon code={material.code} size={15} />
                    </span>
                    <div>
                      <div className="strong small">{material.name}</div>
                      <div className="tiny muted" style={{ maxWidth: 340 }}>
                        {material.description}
                      </div>
                    </div>
                  </div>
                </td>
                <td className="small">{material.code}</td>
                <td>
                  {material.hazardous ? (
                    <Badge tone="amber">
                      <ShieldAlert size={11} /> {t('admin.hazardous')}
                    </Badge>
                  ) : (
                    <span className="small muted">—</span>
                  )}
                </td>
                <td>
                  <Badge tone={material.active ? 'green' : 'grey'}>
                    {material.active ? t('common.yes') : t('common.no')}
                  </Badge>
                </td>
                <td>
                  <div className="row" style={{ gap: 6, justifyContent: 'flex-end' }}>
                    <button type="button" className="btn btn-secondary btn-sm" onClick={() => openEdit(material)}>
                      <Pencil size={13} /> {t('common.edit')}
                    </button>
                    <button type="button" className="btn btn-ghost btn-sm" onClick={() => toggleActive(material)}>
                      {material.active ? t('common.deactivate') : t('common.activate')}
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="table-scroll-hint">{t('common.tableScroll')}</p>

      <Modal open={open} onClose={() => setOpen(false)} title={editing ? t('common.edit') : t('admin.addMaterial')} wide>
        <form className="form" onSubmit={save} noValidate>
          {formError ? <div className="form-alert error">{formError}</div> : null}
          <div className="input-grid">
            <Field label={t('admin.materialCode')} hint={t('admin.codeHint')}>
              <input
                className="input"
                value={form.code}
                onChange={(event) => setForm({ ...form, code: event.target.value.toUpperCase() })}
                disabled={Boolean(editing)}
                required
                maxLength={40}
              />
            </Field>
            <Field label={t('admin.materialName')}>
              <input
                className="input"
                value={form.name}
                onChange={(event) => setForm({ ...form, name: event.target.value })}
                required
                maxLength={80}
              />
            </Field>
          </div>
          <Field label={t('admin.materialDescription')}>
            <textarea
              className="textarea"
              value={form.description}
              onChange={(event) => setForm({ ...form, description: event.target.value })}
              maxLength={500}
            />
          </Field>
          <div className="input-grid">
            <Field label={t('admin.materialIcon')}>
              <input
                className="input"
                value={form.icon}
                onChange={(event) => setForm({ ...form, icon: event.target.value })}
                maxLength={40}
              />
            </Field>
            <Field label={t('admin.active')}>
              <select
                className="select"
                value={form.active ? 'yes' : 'no'}
                onChange={(event) => setForm({ ...form, active: event.target.value === 'yes' })}
              >
                <option value="yes">{t('common.yes')}</option>
                <option value="no">{t('common.no')}</option>
              </select>
            </Field>
          </div>
          <Field label={t('admin.hazardous')}>
            <select
              className="select"
              value={form.hazardous ? 'yes' : 'no'}
              onChange={(event) => setForm({ ...form, hazardous: event.target.value === 'yes' })}
            >
              <option value="no">{t('common.no')}</option>
              <option value="yes">{t('common.yes')}</option>
            </select>
          </Field>
          <Field label={t('admin.safetyNote')}>
            <textarea
              className="textarea"
              value={form.safetyNote}
              onChange={(event) => setForm({ ...form, safetyNote: event.target.value })}
              maxLength={1000}
            />
          </Field>
          <div className="modal-actions">
            <button type="button" className="btn btn-secondary" onClick={() => setOpen(false)}>
              {t('common.cancel')}
            </button>
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? <Spinner light /> : null} {t('common.save')}
            </button>
          </div>
        </form>
      </Modal>
    </>
  );
}
