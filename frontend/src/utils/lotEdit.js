import { localizeMaterialName } from './serverText.js';

const MAX_WEIGHT = 5000;
const LIMITS = {
  address: 300,
  city: 120,
  district: 120,
  state: 120,
  notes: 500,
  reason: 300,
};

export function initialLotEditForm(lot) {
  const item = lot?.items?.[0] || {};
  return {
    materialId: item.materialId != null ? String(item.materialId) : '',
    estimatedWeightKg: lot?.estimatedWeightKg != null ? String(lot.estimatedWeightKg) : '',
    latitude: lot?.latitude ?? null,
    longitude: lot?.longitude ?? null,
    address: lot?.address || '',
    city: lot?.city || '',
    district: lot?.district || '',
    state: lot?.state || '',
    notes: lot?.notes || '',
    reason: '',
  };
}

/** Client-side checks that match the collector lot edit endpoint. */
export function validateLotEdit(form) {
  if (!form.materialId || !Number.isInteger(Number(form.materialId)) || Number(form.materialId) <= 0) {
    return 'materialRequired';
  }
  if (form.estimatedWeightKg === '' || form.estimatedWeightKg === null || form.estimatedWeightKg === undefined) {
    return 'weightRequired';
  }
  const weight = Number(form.estimatedWeightKg);
  if (!Number.isFinite(weight)) return 'weightRequired';
  if (weight < 0.1 || weight > MAX_WEIGHT) return 'weightRange';
  if (form.latitude !== null && form.latitude !== '' && form.latitude !== undefined) {
    const lat = Number(form.latitude);
    if (!Number.isFinite(lat) || lat < -90 || lat > 90) return 'latitudeInvalid';
  }
  if (form.longitude !== null && form.longitude !== '' && form.longitude !== undefined) {
    const lng = Number(form.longitude);
    if (!Number.isFinite(lng) || lng < -180 || lng > 180) return 'longitudeInvalid';
  }
  for (const [field, max] of Object.entries(LIMITS)) {
    const value = String(form[field] ?? '');
    if (value.trim().length > max) return `${field}TooLong`;
  }
  return null;
}

function nullableText(value) {
  const trimmed = String(value ?? '').trim();
  return trimmed ? trimmed : null;
}

function nullableNumber(value) {
  if (value === null || value === undefined || value === '') return null;
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

export function buildLotEditPayload({ form, lot, requestId, confirmMaterialChange = false }) {
  return {
    materialId: Number(form.materialId),
    estimatedWeightKg: Number(form.estimatedWeightKg),
    latitude: nullableNumber(form.latitude),
    longitude: nullableNumber(form.longitude),
    address: nullableText(form.address),
    city: nullableText(form.city),
    district: nullableText(form.district),
    state: nullableText(form.state),
    notes: nullableText(form.notes),
    reason: nullableText(form.reason),
    expectedVersion: lot?.editVersion ?? 0,
    requestId,
    confirmMaterialChange: Boolean(confirmMaterialChange),
  };
}

function valueOrDash(value) {
  return value === null || value === undefined || value === '' ? '—' : String(value);
}

function sameValue(a, b) {
  if (a === null || a === undefined || a === '') {
    return b === null || b === undefined || b === '';
  }
  if (b === null || b === undefined || b === '') return false;
  if (typeof a === 'number' || typeof b === 'number') {
    const left = Number(a);
    const right = Number(b);
    return Number.isFinite(left) && Number.isFinite(right) && left === right;
  }
  return String(a) === String(b);
}

/** Friendly list of before/after changes for the lot details history card. */
export function summarizeLotEditChanges(t, before = {}, after = {}) {
  const changes = [];
  if (!sameValue(before.materialId, after.materialId) || before.materialCode !== after.materialCode) {
    changes.push(t('lots.editHistoryFields.material', {
      from: localizeMaterialName(t, before.materialName || before.materialCode),
      to: localizeMaterialName(t, after.materialName || after.materialCode),
    }));
  }
  if (!sameValue(before.estimatedWeightKg, after.estimatedWeightKg)) {
    changes.push(t('lots.editHistoryFields.weight', {
      from: valueOrDash(before.estimatedWeightKg),
      to: valueOrDash(after.estimatedWeightKg),
    }));
  }
  for (const field of ['address', 'city', 'district', 'state']) {
    if (!sameValue(before[field], after[field])) {
      changes.push(t(`lots.editHistoryFields.${field}`, {
        from: valueOrDash(before[field]),
        to: valueOrDash(after[field]),
      }));
    }
  }
  if (!sameValue(before.latitude, after.latitude) || !sameValue(before.longitude, after.longitude)) {
    changes.push(t('lots.editHistoryFields.location'));
  }
  if (!sameValue(before.notes, after.notes)) {
    changes.push(t('lots.editHistoryFields.notes'));
  }
  return changes;
}
