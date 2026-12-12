import { createContext, type ReactNode, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { api, onUnauthorized } from '../api/client';
import type { Me } from '../api/types';
import { hardNavigate } from './navigate';

/** Les onglets d'un navigateur partagent le même cookie de session : une connexion dans un onglet change le compte de tous. */
const CHANNEL = 'stageensa-session';

function openChannel(): BroadcastChannel | null {
  return typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(CHANNEL);
}

interface SessionValue {
  me: Me | null;
  loading: boolean;
  refresh: () => Promise<Me | null>;
  login: (email: string, password: string) => Promise<Me>;
  logout: () => Promise<void>;
  expired: boolean;
}

const SessionContext = createContext<SessionValue | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>(null);
  const [loading, setLoading] = useState(true);
  const [expired, setExpired] = useState(false);
  const accountId = useRef<number | null>(null);
  const channel = useRef<BroadcastChannel | null>(null);

  const refresh = useCallback(async () => {
    try {
      const m = await api.get<Me>('/session/me');
      const value = m.authenticated ? m : null;
      accountId.current = value?.id ?? null;
      setMe(value);
      return value;
    } catch {
      setMe(null);
      return null;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refresh();
    onUnauthorized(() => {
      setExpired(true);
      setMe(null);
    });
    return () => onUnauthorized(null);
  }, [refresh]);

  // Si un autre onglet a ouvert ou fermé une session, cet onglet repart sur le compte réellement connecté
  // au lieu d'afficher l'ancien compte et de recevoir des refus « Action non autorisée ».
  useEffect(() => {
    const check = async () => {
      let fresh: Me | null = null;
      try {
        const m = await api.get<Me>('/session/me');
        fresh = m.authenticated ? m : null;
      } catch {
        return;
      }
      if ((fresh?.id ?? null) !== accountId.current) {
        hardNavigate(fresh ? homeOf(fresh) : '/connexion');
      }
    };
    const onVisible = () => {
      if (document.visibilityState === 'visible') void check();
    };
    channel.current = openChannel();
    if (channel.current) channel.current.onmessage = () => void check();
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      document.removeEventListener('visibilitychange', onVisible);
      channel.current?.close();
      channel.current = null;
    };
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const m = await api.post<Me>('/session/login', { email, password });
    // Nouveau jeton CSRF après rotation de session.
    await api.refreshCsrf();
    setExpired(false);
    accountId.current = m.id;
    setMe(m);
    channel.current?.postMessage('changed');
    return m;
  }, []);

  const logout = useCallback(async () => {
    try {
      await api.post('/session/logout');
    } finally {
      accountId.current = null;
      setMe(null);
      channel.current?.postMessage('changed');
      await api.refreshCsrf().catch(() => undefined);
    }
  }, []);

  return <SessionContext.Provider value={{ me, loading, refresh, login, logout, expired }}>{children}</SessionContext.Provider>;
}

export function useSession(): SessionValue {
  const v = useContext(SessionContext);
  if (!v) throw new Error('SessionProvider manquant');
  return v;
}

/** Compte connecté (les routes protégées garantissent sa présence). */
export function useMe(): Me {
  const { me } = useSession();
  if (!me) throw new Error('Session absente');
  return me;
}

export function homeOf(account: Me | null): string {
  switch (account?.role) {
    case 'ETUDIANT': return '/etudiant';
    case 'ENTREPRISE': return account.company?.manager ? '/entreprise/offres' : '/entreprise/conventions';
    case 'ENSEIGNANT': return '/enseignant/encadrements';
    case 'COORDINATEUR': return '/coordination';
    default: return '/connexion';
  }
}
