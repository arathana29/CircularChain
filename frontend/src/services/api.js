import axios from 'axios';

export const TOKEN_KEY = 'cc_token';
export const USER_KEY = 'cc_user';

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  timeout: 20000,
});

export class ApiError extends Error {
  constructor(message, { status, code, fieldErrors } = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors || {};
  }
}

function normalise(error) {
  if (error.response) {
    const data = error.response.data || {};
    return new ApiError(data.message || 'Request failed', {
      status: error.response.status,
      code: data.code,
      fieldErrors: data.fieldErrors,
    });
  }
  if (error.code === 'ECONNABORTED') {
    return new ApiError('The server took too long to respond.', { code: 'TIMEOUT' });
  }
  return new ApiError('Network error', { code: 'NETWORK' });
}

api.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;
    const url = error.config?.url || '';
    if (status === 401 && !url.includes('/api/auth/login')) {
      localStorage.removeItem(TOKEN_KEY);
      localStorage.removeItem(USER_KEY);
      window.dispatchEvent(new Event('cc:session-expired'));
    }
    return Promise.reject(normalise(error));
  }
);

export async function uploadImage(file) {
  const form = new FormData();
  form.append('file', file);
  form.append('folder', 'lots');
  const { data } = await api.post('/api/uploads/images', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });
  return data; // { path, url, size, contentType }
}

export default api;
