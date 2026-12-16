import api, { uploadImage } from '../services/api.js';
import {
  isDue,
  listPendingLots,
  markAttempt,
  removePendingLot,
  updatePendingLot,
} from './db.js';

/** Raised when the session has expired. Queued lots stay untouched. */
export class SyncAuthError extends Error {
  constructor() {
    super('Please log in again to synchronise your saved lots.');
    this.name = 'SyncAuthError';
    this.code = 'AUTH_REQUIRED';
  }
}

/**
 * Sends queued lots to POST /api/lots/sync.
 *
 * - The client UUID is UNIQUE in PostgreSQL, so a repeated sync never
 *   duplicates a lot, even if the response is lost.
 * - A photo is uploaded first. On success its server path is written back to
 *   IndexedDB, so the next retry does not upload the same photo again.
 * - Only lots the server confirms are removed from IndexedDB.
 * - An expired session throws SyncAuthError and leaves every lot in place.
 */
export async function syncPendingLots() {
  const all = await listPendingLots();
  const now = Date.now();
  const queued = all.filter((lot) => isDue(lot, now));

  if (queued.length === 0) {
    return { synced: 0, failed: 0, skipped: all.length, results: [] };
  }

  const payload = [];

  for (const lot of queued) {
    let photoPath = lot.photoPath || null;
    if (!photoPath && lot.photoBlob) {
      try {
        const file = new File([lot.photoBlob], 'lot-photo.jpg', {
          type: lot.photoBlob.type || 'image/jpeg',
        });
        const uploaded = await uploadImage(file);
        photoPath = uploaded.path;
        // Persist the path immediately: a later failure must not orphan the upload.
        await updatePendingLot(lot.clientUuid, { photoPath });
      } catch (err) {
        if (err?.status === 401) throw new SyncAuthError();
        // Keep the lot and its photo; the photo can be retried next time.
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

  let response;
  try {
    response = await api.post('/api/lots/sync', { lots: payload });
  } catch (err) {
    if (err?.status === 401) throw new SyncAuthError();
    if (err?.code === 'NETWORK' || err?.code === 'TIMEOUT') {
      for (const lot of queued) {
        await markAttempt(lot.clientUuid, 'No internet connection. It will retry.');
      }
    } else {
      for (const lot of queued) {
        await markAttempt(lot.clientUuid, err?.message || 'Sync failed. It will retry.');
      }
    }
    return { synced: 0, failed: queued.length, skipped: all.length - queued.length, results: [] };
  }

  const { results = [], synced = 0, failed = 0 } = response.data;

  for (const result of results) {
    if (result.synced) {
      await removePendingLot(result.clientUuid);
    } else {
      await markAttempt(result.clientUuid, result.error);
    }
  }

  return { synced, failed, skipped: all.length - queued.length, results };
}
