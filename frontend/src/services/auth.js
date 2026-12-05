import api from './api.js';

export const login = async (phone, pin) => (await api.post('/api/auth/login', { phone, pin })).data;

export const registerCollector = async (payload) =>
  (await api.post('/api/auth/register', payload)).data;

export const registerRecycler = async (payload) =>
  (await api.post('/api/auth/recycler/register', payload)).data;

export const me = async () => (await api.get('/api/auth/me')).data;
