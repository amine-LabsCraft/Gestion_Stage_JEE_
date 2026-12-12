import { useCallback, useEffect, useRef, useState } from 'react';
import { ApiError } from '../api/client';

export interface Loadable<T> {
  data: T | undefined;
  error: ApiError | null;
  loading: boolean;
  reload: () => void;
}

/** Charge une ressource et expose chargement, erreur et rechargement (après conflit par exemple). */
export function useLoad<T>(loader: () => Promise<T>, deps: unknown[]): Loadable<T> {
  const [data, setData] = useState<T>();
  const [error, setError] = useState<ApiError | null>(null);
  const [loading, setLoading] = useState(true);
  const [tick, setTick] = useState(0);
  const loaderRef = useRef(loader);
  loaderRef.current = loader;

  useEffect(() => {
    let alive = true;
    setLoading(true);
    setError(null);
    loaderRef.current()
      .then((d) => {
        if (alive) {
          setData(d);
          setError(null);
        }
      })
      .catch((e: unknown) => {
        if (!alive) return;
        // Un filtre ou une année a pu changer. Ne pas afficher les résultats précédents en cas d'échec.
        setData(undefined);
        setError(e instanceof ApiError ? e : new ApiError(0, { detail: String(e) }));
      })
      .finally(() => alive && setLoading(false));
    return () => {
      alive = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, tick]);

  const reload = useCallback(() => setTick((t) => t + 1), []);
  return { data, error, loading, reload };
}

export interface Submit {
  pending: boolean;
  error: ApiError | null;
  run: <R>(action: () => Promise<R>, onDone?: (r: R) => void) => Promise<void>;
  clear: () => void;
}

/** Envoi d’une action : bouton désactivé pendant la requête, erreur conservée pour le résumé. */
export function useSubmit(): Submit {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);
  const run = useCallback(async <R,>(action: () => Promise<R>, onDone?: (r: R) => void) => {
    setPending(true);
    setError(null);
    try {
      const r = await action();
      onDone?.(r);
    } catch (e) {
      setError(e instanceof ApiError ? e : new ApiError(0, { detail: String(e) }));
    } finally {
      setPending(false);
    }
  }, []);
  return { pending, error, run, clear: () => setError(null) };
}
