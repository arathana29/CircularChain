import Dexie from 'dexie';

/**
 * Local database on the collector's phone.
 * pendingLots keeps every lot that has not been confirmed by the server yet,
 * including the photo blob, so nothing is lost if the app closes.
 */
export const db = new Dexie('circularchain');

db.version(1).stores({
  pendingLots: 'clientUuid, createdAt',
  meta: 'key',
});

export async function savePendingLot(lot) {
  await db.pendingLots.put(lot);
}

export async function listPendingLots() {
  return db.pendingLots.toArray();
}

export async function removePendingLot(clientUuid) {
  await db.pendingLots.delete(clientUuid);
}

export async function countPendingLots() {
  try {
    return await db.pendingLots.count();
  } catch {
    return 0;
  }
}

export async function markAttempt(clientUuid, error) {
  const lot = await db.pendingLots.get(clientUuid);
  if (lot) {
    await db.pendingLots.put({
      ...lot,
      attempts: (lot.attempts || 0) + 1,
      lastError: error || null,
      lastAttemptAt: new Date().toISOString(),
    });
  }
}
