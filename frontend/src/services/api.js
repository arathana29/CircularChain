import axios from 'axios';

export const TOKEN_KEY = 'cc_token';
export const USER_KEY = 'cc_user';
export const REFRESH_KEY = 'cc_refresh';

const baseURL = import.meta.env.VITE_API_BASE_URL || '';

const api = axios.create({
  baseURL,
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

/** One refresh in flight at a time, shared by every failed request. */
let refreshPromise = null;

async function refreshSession() {
  const refreshToken = localStorage.getItem(REFRESH_KEY);
  if (!refreshToken) {
    throw new Error('no refresh token');
  }
  const { data } = await axios.post(
    `${baseURL}/api/auth/refresh`,
    { refreshToken },
    { timeout: 20000 }
  );
  localStorage.setItem(TOKEN_KEY, data.token);
  localStorage.setItem(REFRESH_KEY, data.refreshToken);
  localStorage.setItem(USER_KEY, JSON.stringify(data.user));
  return data.token;
}

export function storeSession(auth) {
  localStorage.setItem(TOKEN_KEY, auth.token);
  if (auth.refreshToken) {
    localStorage.setItem(REFRESH_KEY, auth.refreshToken);
  }
  localStorage.setItem(USER_KEY, JSON.stringify(auth.user));
}

export function clearSession() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(REFRESH_KEY);
  localStorage.removeItem(USER_KEY);
}

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const status = error.response?.status;
    const url = error.config?.url || '';
    // A wrong current PIN on change-pin is a form error, not an expired session.
    const isAuthCall =
      url.includes('/api/auth/login') ||
      url.includes('/api/auth/refresh') ||
      url.includes('/api/auth/change-pin');

    // Try one silent refresh, then replay the original request once.
    if (status === 401 && !isAuthCall && !error.config?.__retried) {
      try {
        refreshPromise = refreshPromise || refreshSession();
        const token = await refreshPromise;
        refreshPromise = null;
        error.config.__retried = true;
        error.config.headers = { ...error.config.headers, Authorization: `Bearer ${token}` };
        return api.request(error.config);
      } catch {
        refreshPromise = null;
        localStorage.removeItem(TOKEN_KEY);
        localStorage.removeItem(REFRESH_KEY);
        // Queued offline lots stay in IndexedDB: never delete them here.
        window.dispatchEvent(new Event('cc:session-expired'));
      }
    }

    if (status === 401 && !isAuthCall) {
      localStorage.removeItem(TOKEN_KEY);
      localStorage.removeItem(REFRESH_KEY);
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
