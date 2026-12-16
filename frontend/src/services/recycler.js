import api from './api.js';

export const listIncoming = async () => (await api.get('/api/recycler/lots')).data;

export const getIncoming = async (id) => (await api.get(`/api/recycler/lots/${id}`)).data;

export const acceptLot = async (id) => (await api.post(`/api/recycler/lots/${id}/accept`)).data;

export const rejectLot = async (id, reason) =>
  (await api.post(`/api/recycler/lots/${id}/reject`, { reason })).data;

export const makeOffer = async (id, pricePerKg, note) =>
  (await api.post(`/api/recycler/lots/${id}/offer`, { pricePerKg, note })).data;

/** Step one of the two-sided handover: submit the final numbers. */
export const confirmHandover = async (id, payload) =>
  (await api.post(`/api/recycler/lots/${id}/confirm-handover`, payload)).data;

export const recordPayment = async (handoverId, payload) =>
  (await api.post(`/api/recycler/handovers/${handoverId}/payment`, payload)).data;

export const getProfile = async () => (await api.get('/api/recycler/profile')).data;

export const updateMaterials = async (materials, minQuantityKg) =>
  (await api.put('/api/recycler/materials', { materials, minQuantityKg })).data;

export const getStats = async () => (await api.get('/api/recycler/stats')).data;

export const listTransactions = async () => (await api.get('/api/recycler/transactions')).data;
