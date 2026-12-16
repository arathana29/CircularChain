import api from './api.js';

/** Downloads the caller's own data as JSON. The server scopes it to the token. */
export async function downloadMyData() {
  const { data } = await api.get('/api/privacy/export');
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = 'circularchain-data.json';
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

export const acceptConsent = async (version) =>
  (await api.post('/api/privacy/consent', { version })).data;

export const requestErasure = async () => (await api.post('/api/privacy/erasure-request')).data;

export const listRequests = async () => (await api.get('/api/privacy/requests')).data;
