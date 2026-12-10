import { ApiError, api, query } from './client';

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/problem+json' } });
}

describe('client API', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
  });

  it('transforme un ProblemDetail en ApiError avec code et champs', async () => {
    document.cookie = 'XSRF-TOKEN=jeton-fictif; path=/';
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(json(409, {
      status: 409, code: 'OFFER_FULL', detail: 'Toutes les places sont réservées.', fieldErrors: [{ field: 'places', message: 'Complet' }],
    }));
    const error = await api.post('/applications/1/accept').catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).code).toBe('OFFER_FULL');
    expect((error as ApiError).isConflict).toBe(true);
    expect((error as ApiError).fieldErrors[0].field).toBe('places');
  });

  it('envoie le jeton CSRF et rejoue une fois après CSRF_INVALID', async () => {
    document.cookie = 'XSRF-TOKEN=ancien; path=/';
    const fetchMock = vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(json(403, { code: 'CSRF_INVALID', detail: 'Jeton expiré' }))
      .mockImplementationOnce(async () => { document.cookie = 'XSRF-TOKEN=nouveau; path=/'; return json(200, { token: 'nouveau' }); })
      .mockResolvedValueOnce(json(200, { id: 7 }));
    const r = await api.post<{ id: number }>('/company/offers', { title: 'x' });
    expect(r.id).toBe(7);
    const headers = (call: number) => (fetchMock.mock.calls[call][1] as RequestInit).headers as Record<string, string>;
    expect(headers(0)['X-XSRF-TOKEN']).toBe('ancien');
    expect(headers(2)['X-XSRF-TOKEN']).toBe('nouveau');
  });

  it('construit une requête en ignorant les valeurs vides', () => {
    expect(query({ q: 'java', type: '', city: null, page: 0 })).toBe('?q=java&page=0');
    expect(query({})).toBe('');
  });
});
