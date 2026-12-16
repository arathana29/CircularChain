import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import * as authApi from '../services/auth.js';
import { REFRESH_KEY, TOKEN_KEY, USER_KEY, clearSession, storeSession } from '../services/api.js';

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
    storeSession(auth);
    setToken(auth.token);
    setUser(auth.user);
  }, []);

  const logout = useCallback(async () => {
    const refreshToken = localStorage.getItem(REFRESH_KEY);
    // End the local session at once; a slow or failed revoke call must not keep the user signed in.
    clearSession();
    setToken(null);
    setUser(null);
    try {
      if (refreshToken) await authApi.logout(refreshToken);
    } catch {
      // A failed logout call must not trap the user in the session.
    }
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
      .catch((error) => {
        if (cancelled) return;
        // An offline start must not end the session. The cached user and the
        // stored token stay in place; the first successful call revalidates
        // them, and a real 401 still signs the user out.
        if (error?.code === 'NETWORK' || error?.code === 'TIMEOUT') {
          return;
        }
        clearSession();
        setToken(null);
        setUser(null);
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

  const changePin = useCallback(
    async (currentPin, newPin) => {
      const auth = await authApi.changePin(currentPin, newPin);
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
    () => ({
      token,
      user,
      booting,
      login,
      logout,
      changePin,
      registerCollector,
      registerRecycler,
      refresh,
    }),
    [token, user, booting, login, logout, changePin, registerCollector, registerRecycler, refresh]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
