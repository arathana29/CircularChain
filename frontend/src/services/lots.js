import api from './api.js';

export const listLots = async () => (await api.get('/api/lots')).data;

export const getLot = async (id) => (await api.get(`/api/lots/${id}`)).data;

export const createLot = async (payload) => (await api.post('/api/lots', payload)).data;

export const syncLots = async (lots) => (await api.post('/api/lots/sync', { lots })).data;

export const getMatches = async (id) => (await api.get(`/api/lots/${id}/matches`)).data;

export const getJourney = async (id) => (await api.get(`/api/lots/${id}/journey`)).data;

export const selectRecycler = async (lotId, recyclerId) =>
  (await api.post(`/api/lots/${lotId}/select-recycler`, { recyclerId })).data;

export const cancelSelection = async (lotId) =>
  (await api.delete(`/api/lots/${lotId}/selection`)).data;
