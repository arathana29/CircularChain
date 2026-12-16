import Dexie from 'dexie';

/**
 * Local database on the collector's phone.
 *
 * pendingLots keeps every lot that has not been confirmed by the server yet,
 * including the photo blob. A queued lot is removed only after the server
 * confirms it. Nothing else deletes a queued lot: not a failed upload, not an
 * expired session.
 *
 * Fields:
 *   status        QUEUED | FAILED | DEAD (dead letter after repeated failures)
 *   attempts      number of failed sync attempts
 *   nextAttemptAt ISO time of the next allowed retry (exponential backoff)
 *   lastError     short, user-friendly reason for the last failure
 *   photoPath     server path once the photo upload succeeded
 */
export const db = new Dexie('circularchain');

db.version(1).stores({
  pendingLots: 'clientUuid, createdAt',
  meta: 'key',
});

export async function savePendingLot(lot) {
  await db.pendingLots.put({ status: 'QUEUED', attempts: 0, ...lot });
}

export async function listPendingLots() {
  return db.pendingLots.toArray();
}

export async function getPendingLot(clientUuid) {
  return db.pendingLots.get(clientUuid);
}

export async function updatePendingLot(clientUuid, changes) {
  const lot = await db.pendingLots.get(clientUuid);
  if (lot) {
    await db.pendingLots.put({ ...lot, ...changes });
  }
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

/** A lot is retryable when it is not in the dead-letter state and its backoff has elapsed. */
export function isDue(lot, now = Date.now()) {
  if (lot.status === 'DEAD') return false;
  if (!lot.nextAttemptAt) return true;
  const next = new Date(lot.nextAttemptAt).getTime();
  return Number.isNaN(next) || next <= now;
}

export const MAX_SYNC_ATTEMPTS = 5;

/** Backoff: 1, 2, 4, 8 minutes (capped at 30). */
export function backoffMs(attempts) {
  const minutes = Math.min(30, 2 ** Math.max(0, attempts - 1));
  return minutes * 60 * 1000;
}

export async function markAttempt(clientUuid, error) {
  const lot = await db.pendingLots.get(clientUuid);
  if (!lot) return;
  const attempts = (lot.attempts || 0) + 1;
  const dead = attempts >= MAX_SYNC_ATTEMPTS;
  await db.pendingLots.put({
    ...lot,
    attempts,
    lastError: error || null,
    lastAttemptAt: new Date().toISOString(),
    nextAttemptAt: new Date(Date.now() + backoffMs(attempts)).toISOString(),
    status: dead ? 'DEAD' : 'FAILED',
  });
}

/** Puts a dead-letter lot back in the queue for one more manual try. */
export async function retryPendingLot(clientUuid) {
  const lot = await db.pendingLots.get(clientUuid);
  if (!lot) return;
  await db.pendingLots.put({
    ...lot,
    attempts: 0,
    status: 'QUEUED',
    nextAttemptAt: null,
    lastError: null,
  });
}
