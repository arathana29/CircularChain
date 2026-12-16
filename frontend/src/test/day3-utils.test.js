import { describe, it, expect } from 'vitest';
import { emptyIncomingFilters, filterAndSortIncomingLots } from '../utils/incomingLots.js';
import { redactSensitiveText } from '../utils/audit.js';
import { newRequestId, validateAdjustment } from '../utils/adjustment.js';

const lots = [
  {
    lotId: 11,
    status: 'MATCHED',
    city: 'Coimbatore',
    collectorName: 'Murugan',
    estimatedWeightKg: 10,
    expectedPricePerKg: 210,
    estimatedValue: 2100,
    createdAt: '2026-12-10T09:00:00Z',
    items: [{ materialCode: 'PCB', materialName: 'PCB' }],
    myOffer: { status: 'PENDING', pricePerKg: 205 },
  },
  {
    lotId: 12,
    status: 'HANDED_OVER',
    city: 'Erode',
    collectorName: 'Selvi',
    estimatedWeightKg: 25,
    expectedPricePerKg: 320,
    estimatedValue: 8000,
    createdAt: '2026-12-12T09:00:00Z',
    items: [{ materialCode: 'CABLE', materialName: 'Cable' }],
    myOffer: { status: 'ACCEPTED', pricePerKg: 320 },
  },
  {
    lotId: 13,
    status: 'COMPLETED',
    city: 'Coimbatore',
    collectorName: 'Ravi',
    estimatedWeightKg: 5,
    expectedPricePerKg: null,
    estimatedValue: null,
    createdAt: '2026-12-11T09:00:00Z',
    items: [{ materialCode: 'BATTERY', materialName: 'Battery' }],
    myOffer: null,
  },
];

describe('filterAndSortIncomingLots', () => {
  it('searches real lot fields and combines filters predictably', () => {
    const found = filterAndSortIncomingLots(lots, { query: 'murugan' });
    expect(found.map((lot) => lot.lotId)).toEqual([11]);

    const combined = filterAndSortIncomingLots(lots, {
      material: 'BATTERY',
      city: 'Coimbatore',
      status: 'COMPLETED',
      offerStatus: 'NONE',
      minWeight: '4',
      maxWeight: '6',
    });
    expect(combined.map((lot) => lot.lotId)).toEqual([13]);

    const byNumber = filterAndSortIncomingLots(lots, { query: '#012' });
    expect(byNumber.map((lot) => lot.lotId)).toEqual([12]);
  });

  it('sorts with a clear order and keeps missing prices last', () => {
    expect(filterAndSortIncomingLots(lots, { sort: 'newest' }).map((lot) => lot.lotId))
      .toEqual([12, 13, 11]);
    expect(filterAndSortIncomingLots(lots, { sort: 'oldest' }).map((lot) => lot.lotId))
      .toEqual([11, 13, 12]);
    expect(filterAndSortIncomingLots(lots, { sort: 'price_desc' }).map((lot) => lot.lotId))
      .toEqual([12, 11, 13]);
    expect(filterAndSortIncomingLots(lots, { sort: 'value_desc' }).map((lot) => lot.lotId))
      .toEqual([12, 11, 13]);
    expect(filterAndSortIncomingLots(lots, { sort: 'weight_desc' }).map((lot) => lot.lotId))
      .toEqual([12, 11, 13]);
    expect(filterAndSortIncomingLots(lots, { sort: 'weight_asc' }).map((lot) => lot.lotId))
      .toEqual([13, 11, 12]);
  });

  it('returns an empty list for no match and the full list after clearing filters', () => {
    expect(filterAndSortIncomingLots(lots, { query: 'nothing-matches' })).toEqual([]);
    expect(filterAndSortIncomingLots(lots, { ...emptyIncomingFilters }).map((lot) => lot.lotId))
      .toEqual([12, 13, 11]);
  });

  it('filters by offer status and weight range', () => {
    expect(filterAndSortIncomingLots(lots, { offerStatus: 'ACCEPTED' }).map((lot) => lot.lotId))
      .toEqual([12]);
    expect(filterAndSortIncomingLots(lots, { minWeight: '8' }).map((lot) => lot.lotId))
      .toEqual([12, 11]);
    expect(filterAndSortIncomingLots(lots, { maxWeight: '8' }).map((lot) => lot.lotId))
      .toEqual([13]);
  });
});

describe('redactSensitiveText', () => {
  it('hides credential-like values but keeps ordinary audit metadata', () => {
    expect(redactSensitiveText('lot=7 amount=10.00')).toBe('lot=7 amount=10.00');
    expect(redactSensitiveText('pin=123456 token: abc.def')).toBe('pin=[hidden] token=[hidden]');
    expect(redactSensitiveText('Authorization: Bearer secret-token')).toBe(
      'Authorization=[hidden]'
    );
    expect(redactSensitiveText('sent Bearer secret-token')).toBe('sent Bearer [hidden]');
  });
});

describe('validateAdjustment', () => {
  it('accepts a non-zero amount with a meaningful reason', () => {
    expect(validateAdjustment({ amount: '-25.50', reason: 'Moisture correction' })).toBeNull();
    expect(validateAdjustment({ amount: '100', reason: 'Bonus correction' })).toBeNull();
  });

  it('rejects missing, zero and oversized amounts and weak reasons', () => {
    expect(validateAdjustment({ amount: '', reason: 'Valid reason' })).toBe('amountRequired');
    expect(validateAdjustment({ amount: 'abc', reason: 'Valid reason' })).toBe('amountRequired');
    expect(validateAdjustment({ amount: '0', reason: 'Valid reason' })).toBe('amountNonZero');
    expect(validateAdjustment({ amount: '1000000000000', reason: 'Valid reason' })).toBe('amountTooLarge');
    expect(validateAdjustment({ amount: '-10', reason: 'x' })).toBe('reasonRequired');
    expect(validateAdjustment({ amount: '-10', reason: 'a'.repeat(201) })).toBe('reasonTooLong');
  });

  it('creates a unique request id', () => {
    const first = newRequestId();
    const second = newRequestId();
    expect(first).toBeTruthy();
    expect(first).not.toBe(second);
  });
});
