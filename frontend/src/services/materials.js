import api from './api.js';

export const listMaterials = async () => (await api.get('/api/materials')).data;

export const getMaterial = async (id) => (await api.get(`/api/materials/${id}`)).data;
