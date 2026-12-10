/** Client HTTP commun : session par cookie, jeton CSRF, erreurs ProblemDetail typées. */

export interface FieldError {
  field: string;
  message: string;
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: FieldError[];
  readonly body: Record<string, unknown>;

  constructor(status: number, body: Record<string, unknown>) {
    const detail = typeof body.detail === 'string' ? body.detail : 'La requête a échoué.';
    super(detail);
    this.status = status;
    this.code = typeof body.code === 'string' ? body.code : `HTTP_${status}`;
    this.fieldErrors = Array.isArray(body.fieldErrors) ? (body.fieldErrors as FieldError[]) : [];
    this.body = body;
  }

  /** Les conflits (409) signalent une donnée modifiée par ailleurs : l’écran doit recharger. */
  get isConflict(): boolean {
    return this.status === 409;
  }
}

const BASE = '/api/v1';
let unauthorizedHandler: (() => void) | null = null;

export function onUnauthorized(handler: (() => void) | null): void {
  unauthorizedHandler = handler;
}

function readCookie(name: string): string | null {
  const match = document.cookie.split('; ').find((c) => c.startsWith(`${name}=`));
  return match ? decodeURIComponent(match.slice(name.length + 1)) : null;
}

async function csrfToken(force = false): Promise<string> {
  const existing = readCookie('XSRF-TOKEN');
  if (existing && !force) {
    return existing;
  }
  const res = await fetch(`${BASE}/session/csrf`, { credentials: 'same-origin' });
  const body = (await res.json()) as { token?: string };
  return readCookie('XSRF-TOKEN') ?? body.token ?? '';
}

async function parseError(res: Response): Promise<ApiError> {
  let body: Record<string, unknown> = {};
  try {
    body = (await res.json()) as Record<string, unknown>;
  } catch {
    body = { detail: res.status >= 500 ? 'Le service est momentanément indisponible.' : 'La requête a échoué.' };
  }
  return new ApiError(res.status, body);
}

async function request<T>(method: string, path: string, body?: unknown, retry = true): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' };
  const init: RequestInit = { method, headers, credentials: 'same-origin' };
  if (method !== 'GET') {
    headers['X-XSRF-TOKEN'] = await csrfToken();
  }
  if (body instanceof FormData) {
    init.body = body;
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    init.body = JSON.stringify(body);
  }
  let res: Response;
  try {
    res = await fetch(BASE + path, init);
  } catch {
    throw new ApiError(0, { detail: 'Connexion au serveur impossible. Vérifiez votre réseau puis réessayez.', code: 'NETWORK' });
  }
  if (!res.ok) {
    const error = await parseError(res);
    if (retry && error.code === 'CSRF_INVALID') {
      await csrfToken(true);
      return request<T>(method, path, body, false);
    }
    if (error.status === 401 && !path.startsWith('/session/')) {
      unauthorizedHandler?.();
    }
    throw error;
  }
  if (res.status === 204 || res.headers.get('Content-Length') === '0') {
    return undefined as T;
  }
  const type = res.headers.get('Content-Type') ?? '';
  return (type.includes('json') ? await res.json() : await res.text()) as T;
}

export const api = {
  get: <T>(path: string) => request<T>('GET', path),
  post: <T>(path: string, body?: unknown) => request<T>('POST', path, body ?? {}),
  put: <T>(path: string, body?: unknown) => request<T>('PUT', path, body ?? {}),
  del: <T>(path: string) => request<T>('DELETE', path),
  upload: <T>(path: string, form: FormData) => request<T>('POST', path, form),
  refreshCsrf: () => csrfToken(true),
};

/** Construit une chaîne de requête en ignorant les valeurs vides. */
export function query(params: Record<string, string | number | boolean | null | undefined>): string {
  const q = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v != null && v !== undefined && v !== '') {
      q.set(k, String(v));
    }
  });
  const s = q.toString();
  return s ? `?${s}` : '';
}

export function documentUrl(id: number | null | undefined): string | null {
  return id ? `${BASE}/documents/${id}` : null;
}
