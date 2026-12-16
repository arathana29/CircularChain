import { describe, it, expect } from 'vitest';
import en from '../i18n/en.json';
import ta from '../i18n/ta.json';

function flatten(obj, prefix = '') {
  const out = {};
  for (const k of Object.keys(obj)) {
    const v = obj[k];
    const key = prefix ? `${prefix}.${k}` : k;
    if (v && typeof v === 'object' && !Array.isArray(v)) flatten(v, key, out);
    else out[key] = v;
  }
  return out;
}

describe('i18n parity', () => {
  it('en and ta have identical key sets', () => {
    const e = Object.keys(flatten(en)).sort();
    const t = Object.keys(flatten(ta)).sort();
    const missingInTa = e.filter((k) => !t.includes(k));
    const missingInEn = t.filter((k) => !e.includes(k));
    expect(missingInTa).toEqual([]);
    expect(missingInEn).toEqual([]);
  });

  it('en and ta use the same interpolation placeholders for every key', () => {
    const e = flatten(en);
    const t = flatten(ta);
    const placeholders = (value) => [...String(value).matchAll(/\{\{(\w+)\}\}/g)]
      .map((match) => match[1]).sort();
    const mismatches = Object.keys(e).filter((key) =>
      placeholders(e[key]).join(',') !== placeholders(t[key]).join(',')
    );
    expect(mismatches).toEqual([]);
  });
});
