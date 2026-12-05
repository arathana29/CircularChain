import api from './api.js';

export const listEntries = async () => (await api.get('/api/ledger')).data;

export const getSummary = async () => (await api.get('/api/ledger/summary')).data;
