import api, { uploadImage } from '../services/api.js';
import { listPendingLots, markAttempt, removePendingLot } from './db.js';

/**
 * Sends every queued lot to POST /api/lots/sync.
 *
 * - The client UUID is generated on the phone and is UNIQUE in PostgreSQL, so
 *   a repeated sync can never create a duplicate lot.
 * - Photos are uploaded first; if that fails the lot is still syncable without
 *   a photo rather than losing the record.
 * - Only lots the backend confirms are removed from IndexedDB.
 */
export async function syncPendingLots() {
  const queued = await listPendingLots();
  if (queued.length === 0) {
    return { synced: 0, failed: 0, results: [] };
  }

  const payload = [];
  const photoByUuid = new Map();

  for (const lot of queued) {
    let photoPath = lot.photoPath || null;
    if (!photoPath && lot.photoBlob) {
      try {
        const file = new File([lot.photoBlob], 'lot-photo.jpg', {
          type: lot.photoBlob.type || 'image/jpeg',
        });
        const uploaded = await uploadImage(file);
        photoPath = uploaded.path;
        photoByUuid.set(lot.clientUuid, uploaded.path);
      } catch {
        // Keep the lot; a photo can be added later from the lot detail screen.
      }
    }
    payload.push({
      clientUuid: lot.clientUuid,
      materialId: lot.materialId,
      estimatedWeightKg: lot.estimatedWeightKg,
      photoPath,
      latitude: lot.latitude ?? null,
      longitude: lot.longitude ?? null,
      address: lot.address || null,
      city: lot.city || null,
      notes: lot.notes || null,
      predictedLabel: lot.predictedLabel || null,
      predictedConfidence: lot.predictedConfidence ?? null,
      capturedAt: lot.createdAt,
    });
  }

  const response = await api.post('/api/lots/sync', { lots: payload });
  const { results = [], synced = 0, failed = 0 } = response.data;

  for (const result of results) {
    if (result.synced) {
      await removePendingLot(result.clientUuid);
    } else {
      await markAttempt(result.clientUuid, result.error);
    }
  }

  return { synced, failed, results, photoByUuid };
}
