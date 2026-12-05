import api from './api.js';

export const getPriceStats = async (materialId, { city, offer } = {}) => {
  const params = {};
  if (city) params.city = city;
  if (offer !== undefined && offer !== null && offer !== '') params.offer = offer;
  return (await api.get(`/api/prices/${materialId}`, { params })).data;
};
