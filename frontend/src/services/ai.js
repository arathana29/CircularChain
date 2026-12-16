import api from './api.js';

export const getAiStatus = async () => (await api.get('/api/ai/status')).data;

/** Server-side preview classification. The image is the only input. */
export const classifyImage = async (file) => {
  const form = new FormData();
  form.append('file', file);
  return (await api.post('/api/ai/classify', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 25000,
  })).data;
};
