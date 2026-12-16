import api from './api.js';

export const login = async (phone, pin) => (await api.post('/api/auth/login', { phone, pin })).data;

export const registerCollector = async (payload) =>
  (await api.post('/api/auth/register', payload)).data;

export const registerRecycler = async (payload) =>
  (await api.post('/api/auth/recycler/register', payload)).data;

export const changePin = async (currentPin, newPin) =>
  (await api.post('/api/auth/change-pin', { currentPin, newPin })).data;

export const logout = async (refreshToken) => {
  await api.post('/api/auth/logout', { refreshToken });
};

export const me = async () => (await api.get('/api/auth/me')).data;
