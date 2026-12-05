import api from './api.js';

export const getDashboard = async () => (await api.get('/api/admin/dashboard')).data;

export const listRecyclers = async () => (await api.get('/api/admin/recyclers')).data;
export const approveRecycler = async (id) => (await api.put(`/api/admin/recyclers/${id}/approve`)).data;
export const rejectRecycler = async (id) => (await api.put(`/api/admin/recyclers/${id}/reject`)).data;
export const updateRecycler = async (id, payload) =>
  (await api.put(`/api/admin/recyclers/${id}`, payload)).data;

export const listUsers = async () => (await api.get('/api/admin/users')).data;
export const setUserActive = async (id, active) =>
  api.put(`/api/admin/users/${id}/active`, null, { params: { active } });

export const listMaterials = async () => (await api.get('/api/admin/materials')).data;
export const createMaterial = async (payload) => (await api.post('/api/admin/materials', payload)).data;
export const updateMaterial = async (id, payload) =>
  (await api.put(`/api/admin/materials/${id}`, payload)).data;

export const listPrices = async () => (await api.get('/api/admin/prices')).data;
export const createPrice = async (payload) => (await api.post('/api/admin/prices', payload)).data;

export const listLots = async () => (await api.get('/api/admin/lots')).data;
export const listTransactions = async () => (await api.get('/api/admin/transactions')).data;
export const listFlagged = async () => (await api.get('/api/admin/flagged')).data;
