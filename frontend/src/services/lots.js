import api from './api.js';

export const listLots = async (params) => (await api.get('/api/lots', { params })).data;

export const getLot = async (id) => (await api.get(`/api/lots/${id}`)).data;

export const createLot = async (payload) => (await api.post('/api/lots', payload)).data;

/** Safe collector edit, allowed only before recycler or financial activity. */
export const editLot = async (id, payload) => (await api.put(`/api/lots/${id}`, payload)).data;

export const syncLots = async (lots) => (await api.post('/api/lots/sync', { lots })).data;

export const getMatches = async (id) => (await api.get(`/api/lots/${id}/matches`)).data;

export const getJourney = async (id) => (await api.get(`/api/lots/${id}/journey`)).data;

export const selectRecycler = async (lotId, recyclerId) =>
  (await api.post(`/api/lots/${lotId}/select-recycler`, { recyclerId })).data;

export const cancelSelection = async (lotId) =>
  (await api.delete(`/api/lots/${lotId}/selection`)).data;

/** Step two of the two-sided handover: the collector confirms the numbers. */
export const confirmHandover = async (lotId, acceptPriceDeviation) =>
  (await api.post(`/api/lots/${lotId}/confirm-handover`, { acceptPriceDeviation })).data;

export const rejectHandover = async (lotId, reason) =>
  (await api.post(`/api/lots/${lotId}/reject-handover`, { reason })).data;

export const confirmPayment = async (lotId) =>
  (await api.post(`/api/lots/${lotId}/payment/confirm`)).data;

export const verifyMaterial = async (lotId, itemId) =>
  (await api.post(`/api/lots/${lotId}/items/${itemId}/verify`)).data;

/** Human correction of the material for one item. */
export const correctMaterial = async (lotId, itemId, materialId) =>
  (await api.post(`/api/lots/${lotId}/items/${itemId}/material`, { materialId })).data;

/** Stored AI suggestions for a lot. */
export const getLotAi = async (lotId) => (await api.get(`/api/lots/${lotId}/ai`)).data;

/** Explicit retry after an inference failure. */
export const retryPrediction = async (lotId, itemId) =>
  (await api.post(`/api/lots/${lotId}/items/${itemId}/ai/predict`)).data;
