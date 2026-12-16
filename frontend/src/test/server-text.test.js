import { describe, it, expect } from 'vitest';
import i18n from '../i18n/index.js';
import {
  localizeJourneyNote,
  localizeMatchExplanation,
  localizePriceEstimate,
  localizePriceStatsMessage,
} from '../utils/serverText.js';

const en = i18n.getFixedT('en');
const ta = i18n.getFixedT('ta');

describe('server-written text localisation', () => {
  it('translates known journey notes and material names into Tamil', () => {
    const note = localizeJourneyNote(
      ta,
      'Collector corrected the material from Plastic to Cable'
    );
    expect(note).toContain('பிளாஸ்டிக்');
    expect(note).toContain('கேபிள்');
    expect(note).not.toContain('Collector corrected');
  });

  it('keeps a user-entered rejection reason verbatim', () => {
    const note = localizeJourneyNote(
      ta,
      'Recycler could not take this lot: no truck until Monday'
    );
    expect(note).toContain('மறுசுழற்சியாளரால்');
    expect(note).toContain(': no truck until Monday');
  });

  it('does not translate unknown server or free text', () => {
    const raw = 'Custom note entered by the collector';
    expect(localizeJourneyNote(ta, raw)).toBe(raw);
  });

  it('keeps English journey notes readable and unchanged in meaning', () => {
    expect(localizeJourneyNote(en, "Lot created on the collector's phone and received by the server"))
      .toBe("Lot created on the collector's phone and received by the server");
    expect(localizeJourneyNote(en, 'Recycler could not take this lot: busy'))
      .toBe('Recycler could not take this lot: busy');
  });

  it('builds the Tamil price explanation from structured estimate fields', () => {
    const text = localizePriceEstimate(ta, {
      sourceType: 'VERIFIED_TRANSACTIONS',
      materialName: 'PCB',
      verifiedSampleCount: 4,
      sourcedSampleCount: 8,
      sourcedWindowDays: 30,
      lotWeightKg: 12,
      explanation: 'server English fallback',
    }, 'PCB');
    expect(text).toContain('4');
    expect(text).toContain('12');
    expect(text).not.toContain('server English fallback');
    expect(text).not.toContain('Based on');
  });

  it('falls back to the server explanation when structured fields are absent', () => {
    const fallback = 'Server explanation only';
    expect(localizePriceEstimate(ta, { sourceType: 'SOURCED_MARKET', explanation: fallback }, 'PCB'))
      .toBe(fallback);
  });

  it('localises price statistics messages and the disclaimer', () => {
    const message = localizePriceStatsMessage(ta, {
      available: true,
      reliable: true,
      materialName: 'PCB',
      materialId: 1,
      sampleCount: 7,
      windowDays: 30,
      location: null,
    }, 'PCB');
    expect(message).toContain('7');
    expect(message).not.toContain('Based on');
    expect(ta('serverText.priceStats.disclaimer')).not.toContain('Estimates use');
  });

  it('localises match explanations and keeps the pooling note', () => {
    const text = localizeMatchExplanation(ta, {
      netReturn: 2400,
      transportCost: 140,
      distanceKm: 23.4,
      pricePerKg: 210,
      reliability: 0.91,
      poolingSuitable: true,
      minQuantityKg: 5,
      explanation: 'server English fallback',
    }, true);
    expect(text).toContain('சிறந்த பொருத்தம்');
    expect(text).toContain('5');
    expect(text).not.toContain('server English fallback');
  });
});
