const MAX_ABSOLUTE = 999999999999.99;

/** Client-side checks that match the administrator ledger adjustment endpoint. */
export function validateAdjustment({ amount, reason }) {
  if (amount === '' || amount === null || amount === undefined) return 'amountRequired';
  const value = Number(amount);
  if (!Number.isFinite(value)) return 'amountRequired';
  if (value === 0) return 'amountNonZero';
  if (Math.abs(value) > MAX_ABSOLUTE) return 'amountTooLarge';
  const trimmed = String(reason || '').trim();
  if (trimmed.length < 3) return 'reasonRequired';
  if (trimmed.length > 200) return 'reasonTooLong';
  return null;
}

export function newRequestId() {
  if (globalThis.crypto && typeof globalThis.crypto.randomUUID === 'function') {
    return globalThis.crypto.randomUUID();
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
    const random = (Math.random() * 16) | 0;
    const value = char === 'x' ? random : (random & 0x3) | 0x8;
    return value.toString(16);
  });
}
