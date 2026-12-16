import api from './api.js';

/** Phase 8D estimate with explicit provenance and confidence. */
export const getPriceEstimate = async (materialId, { city, weightKg } = {}) => {
  const params = {};
  if (city) params.city = city;
  if (weightKg) params.weightKg = weightKg;
  return (await api.get(`/api/prices/${materialId}/estimate`, { params })).data;
};

export const getPriceStats = async (materialId, { city, offer } = {}) => {
  const params = {};
  if (city) params.city = city;
  if (offer !== undefined && offer !== null && offer !== '') params.offer = offer;
  return (await api.get(`/api/prices/${materialId}`, { params })).data;
};
