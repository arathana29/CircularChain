/**
 * Defensive display guard. Audit rows should never contain secrets, but if a
 * free-form metadata value ever looks like a credential it is hidden on screen.
 */
export function redactSensitiveText(value) {
  if (value === null || value === undefined) return value;
  return String(value)
    .replace(/\b(pin|token|secret|password|authorization)\s*[=:]\s*(?:Bearer\s+)?[^\s,;]+/gi, '$1=[hidden]')
    .replace(/\bBearer\s+[A-Za-z0-9._~+/-]+=*/gi, 'Bearer [hidden]');
}
