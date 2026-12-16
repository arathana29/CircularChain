import { describe, it, expect } from 'vitest';
import i18n from '../i18n/index.js';
import {
  buildLotEditPayload,
  initialLotEditForm,
  summarizeLotEditChanges,
  validateLotEdit,
} from '../utils/lotEdit.js';

const en = i18n.getFixedT('en');
const ta = i18n.getFixedT('ta');

const form = {
  materialId: '1',
  estimatedWeightKg: '12.5',
  latitude: 11.0168,
  longitude: 76.9558,
  address: 'Kuniyamuthur',
  city: 'Coimbatore',
  district: 'Coimbatore',
  state: 'Tamil Nadu',
  notes: 'Ready for pickup',
  reason: 'Corrected weight',
};

describe('lot edit validation', () => {
  it('accepts a valid edit and rejects invalid material, weight and coordinates', () => {
    expect(validateLotEdit(form)).toBeNull();
    expect(validateLotEdit({ ...form, materialId: '' })).toBe('materialRequired');
    expect(validateLotEdit({ ...form, estimatedWeightKg: '' })).toBe('weightRequired');
    expect(validateLotEdit({ ...form, estimatedWeightKg: '0' })).toBe('weightRange');
    expect(validateLotEdit({ ...form, estimatedWeightKg: '5000.01' })).toBe('weightRange');
    expect(validateLotEdit({ ...form, latitude: 91 })).toBe('latitudeInvalid');
    expect(validateLotEdit({ ...form, longitude: -181 })).toBe('longitudeInvalid');
    expect(validateLotEdit({ ...form, notes: 'x'.repeat(501) })).toBe('notesTooLong');
    expect(validateLotEdit({ ...form, reason: 'x'.repeat(301) })).toBe('reasonTooLong');
  });

  it('builds a payload with null optional fields and current version/request id', () => {
    const lot = { editVersion: 2 };
    const payload = buildLotEditPayload({
      form: {
        ...form,
        address: '  ',
        notes: '  ',
        reason: '  ',
        latitude: '',
        longitude: null,
      },
      lot,
      requestId: 'req-123',
      confirmMaterialChange: true,
    });
    expect(payload).toEqual({
      materialId: 1,
      estimatedWeightKg: 12.5,
      latitude: null,
      longitude: null,
      address: null,
      city: 'Coimbatore',
      district: 'Coimbatore',
      state: 'Tamil Nadu',
      notes: null,
      reason: null,
      expectedVersion: 2,
      requestId: 'req-123',
      confirmMaterialChange: true,
    });
  });

  it('fills the form from the existing lot values', () => {
    const result = initialLotEditForm({
      estimatedWeightKg: 12,
      latitude: 11.0168,
      longitude: 76.9558,
      address: 'Kuniyamuthur',
      city: 'Coimbatore',
      district: 'Coimbatore',
      state: 'Tamil Nadu',
      notes: 'Original',
      items: [{ materialId: 1 }],
    });
    expect(result.materialId).toBe('1');
    expect(result.estimatedWeightKg).toBe('12');
    expect(result.city).toBe('Coimbatore');
    expect(result.longitude).toBe(76.9558);
  });
});

describe('lot edit history summary', () => {
  it('lists every changed field and translates material names in Tamil', () => {
    const before = {
      materialId: 1,
      materialName: 'PCB',
      materialCode: 'PCB',
      estimatedWeightKg: 12,
      address: 'Old Street',
      city: 'Coimbatore',
      district: 'Coimbatore',
      state: 'Tamil Nadu',
      latitude: 11.0168,
      longitude: 76.9558,
      notes: 'Old note',
    };
    const after = {
      ...before,
      materialId: 2,
      materialName: 'Cable',
      materialCode: 'CABLE',
      estimatedWeightKg: 14.5,
      city: 'Erode',
      latitude: 11.1,
      notes: 'New note',
    };
    const english = summarizeLotEditChanges(en, before, after);
    expect(english.some((line) => line.includes('PCB') && line.includes('Cable'))).toBe(true);
    expect(english.some((line) => line.includes('Weight: 12 kg') && line.includes('14.5 kg'))).toBe(true);
    expect(english.some((line) => line.includes('City: Coimbatore') && line.includes('Erode'))).toBe(true);
    expect(english).toContain('Map location updated');
    expect(english).toContain('Notes updated');

    const tamil = summarizeLotEditChanges(ta, before, after);
    expect(tamil.some((line) => line.includes('பிளாஸ்டிக்') || line.includes('Cable') || line.includes('கேபிள்') || line.includes('PCB'))).toBe(true);
    expect(tamil.some((line) => line.includes('எடை'))).toBe(true);
  });

  it('returns no changes when before and after are equal', () => {
    const snapshot = { materialId: 1, materialName: 'PCB', estimatedWeightKg: 12, city: 'X' };
    expect(summarizeLotEditChanges(en, snapshot, { ...snapshot })).toEqual([]);
  });
});
