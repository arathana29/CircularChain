import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import * as authApi from '../services/auth.js';
import { TOKEN_KEY, USER_KEY } from '../services/api.js';

const AuthContext = createContext(null);

function readStoredUser() {
  try {
    const raw = localStorage.getItem(USER_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => localStorage.getItem(TOKEN_KEY));
  const [user, setUser] = useState(readStoredUser);
  const [booting, setBooting] = useState(Boolean(localStorage.getItem(TOKEN_KEY)));

  const persist = useCallback((auth) => {
    localStorage.setItem(TOKEN_KEY, auth.token);
    localStorage.setItem(USER_KEY, JSON.stringify(auth.user));
    setToken(auth.token);
    setUser(auth.user);
  }, []);

  const logout = useCallback(() => {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    setToken(null);
    setUser(null);
  }, []);

  // Validate a stored token once on start-up.
  useEffect(() => {
    let cancelled = false;
    if (!token) {
      setBooting(false);
      return undefined;
    }
    authApi
      .me()
      .then((fresh) => {
        if (cancelled) return;
        localStorage.setItem(USER_KEY, JSON.stringify(fresh));
        setUser(fresh);
      })
      .catch(() => {
        if (!cancelled) logout();
      })
      .finally(() => {
        if (!cancelled) setBooting(false);
      });
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    const onExpired = () => {
      setToken(null);
      setUser(null);
    };
    window.addEventListener('cc:session-expired', onExpired);
    return () => window.removeEventListener('cc:session-expired', onExpired);
  }, []);

  const login = useCallback(
    async (phone, pin) => {
      const auth = await authApi.login(phone.replace(/\s|-/g, ''), pin);
      persist(auth);
      return auth.user;
    },
    [persist]
  );

  const registerCollector = useCallback(
    async (payload) => {
      const auth = await authApi.registerCollector(payload);
      persist(auth);
      return auth.user;
    },
    [persist]
  );

  const registerRecycler = useCallback(
    async (payload) => {
      const auth = await authApi.registerRecycler(payload);
      persist(auth);
      return auth.user;
    },
    [persist]
  );

  const refresh = useCallback(async () => {
    const fresh = await authApi.me();
    localStorage.setItem(USER_KEY, JSON.stringify(fresh));
    setUser(fresh);
    return fresh;
  }, []);

  const value = useMemo(
    () => ({ token, user, booting, login, logout, registerCollector, registerRecycler, refresh }),
    [token, user, booting, login, logout, registerCollector, registerRecycler, refresh]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
