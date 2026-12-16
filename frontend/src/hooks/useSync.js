import { useCallback, useEffect, useRef, useState } from 'react';
import { countPendingLots } from '../utils/db.js';
import { SyncAuthError, syncPendingLots } from '../utils/sync.js';
import { useOnline } from './useOnline.js';

/**
 * One sync at a time for the whole tab.
 *
 * The mutex lives in module scope, not in the hook, so two components that
 * both use useSync() can never start two sync runs. The server-side
 * client_uuid constraint is the second guard.
 */
let inFlight = null;

export function useSync() {
  const online = useOnline();
  const [pending, setPending] = useState(0);
  const [syncing, setSyncing] = useState(false);
  const [authRequired, setAuthRequired] = useState(false);
  const lastError = useRef(null);

  const refreshPending = useCallback(async () => {
    setPending(await countPendingLots());
  }, []);

  const runSync = useCallback(async () => {
    if (inFlight) return inFlight;
    if (!navigator.onLine) return null;

    inFlight = (async () => {
      setSyncing(true);
      try {
        const result = await syncPendingLots();
        lastError.current = null;
        setAuthRequired(false);
        await refreshPending();
        // Refresh the local rows after a success and after a failure, so a
        // failed lot shows its error and the retry action without a reload.
        if (result && (result.synced > 0 || result.failed > 0)) {
          window.dispatchEvent(new Event('cc:lots-synced'));
        }
        return result;
      } catch (err) {
        if (err instanceof SyncAuthError) {
          lastError.current = err;
          setAuthRequired(true);
          window.dispatchEvent(new Event('cc:sync-auth-required'));
          return null;
        }
        throw err;
      } finally {
        setSyncing(false);
        inFlight = null;
      }
    })();

    return inFlight;
  }, [refreshPending]);

  useEffect(() => {
    refreshPending();
    runSync().catch(() => {});
    // Every component using this hook shares the same queue; when one part of
    // the app syncs, refresh the pending count everywhere (sidebar and topbar).
    const onLotsChanged = () => {
      refreshPending();
    };
    window.addEventListener('cc:lots-synced', onLotsChanged);
    return () => window.removeEventListener('cc:lots-synced', onLotsChanged);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (online) runSync().catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [online]);

  return { online, pending, syncing, authRequired, runSync, refreshPending };
}
