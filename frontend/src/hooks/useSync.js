import { useCallback, useEffect, useRef, useState } from 'react';
import { countPendingLots } from '../utils/db.js';
import { syncPendingLots } from '../utils/sync.js';
import { useOnline } from './useOnline.js';

export function useSync() {
  const online = useOnline();
  const [pending, setPending] = useState(0);
  const [syncing, setSyncing] = useState(false);
  const running = useRef(false);

  const refreshPending = useCallback(async () => {
    setPending(await countPendingLots());
  }, []);

  const runSync = useCallback(async () => {
    if (running.current) return null;
    if (!navigator.onLine) return null;
    running.current = true;
    setSyncing(true);
    try {
      const result = await syncPendingLots();
      await refreshPending();
      if (result?.synced > 0) {
        window.dispatchEvent(new Event('cc:lots-synced'));
      }
      return result;
    } finally {
      running.current = false;
      setSyncing(false);
    }
  }, [refreshPending]);

  useEffect(() => {
    refreshPending();
    runSync().catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (online) runSync().catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [online]);

  return { online, pending, syncing, runSync, refreshPending };
}
