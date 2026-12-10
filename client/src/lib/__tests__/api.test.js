import { afterEach, describe, expect, it, vi } from 'vitest';
import { createSecuredFetch } from '../api';

const session = { csrfHeaderName: 'X-XSRF-TOKEN', csrfToken: 'stale' };

function reply(status, body = {}) {
  return Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });
}

function tokenSent(call) {
  return new Headers(call[1]?.headers).get('X-XSRF-TOKEN');
}

describe('createSecuredFetch', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('sends the CSRF token with changes, not with reads', async () => {
    const fetch = vi.fn(() => reply(200));
    vi.stubGlobal('fetch', fetch);
    const securedFetch = createSecuredFetch(session, vi.fn());

    await securedFetch('/api/v1/folders');
    await securedFetch('/api/v1/folders', { method: 'POST', body: '{}' });

    expect(tokenSent(fetch.mock.calls[0])).toBeNull();
    expect(tokenSent(fetch.mock.calls[1])).toBe('stale');
  });

  it('renews a stale token and retries a refused change once, keeping the new token', async () => {
    const fetch = vi.fn()
      .mockReturnValueOnce(reply(403))
      .mockReturnValueOnce(reply(200, { authenticated: true, csrfHeaderName: 'X-XSRF-TOKEN', csrfToken: 'fresh' }))
      .mockReturnValueOnce(reply(201, { id: 'f1' }))
      .mockReturnValueOnce(reply(200));
    vi.stubGlobal('fetch', fetch);
    const securedFetch = createSecuredFetch(session, vi.fn());

    const response = await securedFetch('/api/v1/folders', { method: 'POST', body: '{"name":"New"}' });

    expect(response.status).toBe(201);
    expect(fetch.mock.calls[1][0]).toBe('/api/v1/auth/session');
    expect(fetch.mock.calls[2][1].body).toBe('{"name":"New"}');
    expect(tokenSent(fetch.mock.calls[2])).toBe('fresh');
    await securedFetch('/api/v1/folders/f1', { method: 'DELETE' });
    expect(tokenSent(fetch.mock.calls[3])).toBe('fresh');
  });

  it('gives up after one retry', async () => {
    const fetch = vi.fn()
      .mockReturnValueOnce(reply(403))
      .mockReturnValueOnce(reply(200, { authenticated: true, csrfHeaderName: 'X-XSRF-TOKEN', csrfToken: 'fresh' }))
      .mockReturnValueOnce(reply(403));
    vi.stubGlobal('fetch', fetch);

    const response = await createSecuredFetch(session, vi.fn())('/api/v1/folders', { method: 'POST' });

    expect(response.status).toBe(403);
    expect(fetch).toHaveBeenCalledTimes(3);
  });

  it('signs out when the renewed session is no longer signed in', async () => {
    const fetch = vi.fn()
      .mockReturnValueOnce(reply(403))
      .mockReturnValueOnce(reply(200, { authenticated: false, csrfHeaderName: 'X-XSRF-TOKEN', csrfToken: 'x' }));
    vi.stubGlobal('fetch', fetch);
    const onUnauthenticated = vi.fn();

    await createSecuredFetch(session, onUnauthenticated)('/api/v1/folders', { method: 'POST' });

    expect(onUnauthenticated).toHaveBeenCalled();
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it('does not retry a refused read', async () => {
    const fetch = vi.fn(() => reply(403));
    vi.stubGlobal('fetch', fetch);

    await createSecuredFetch(session, vi.fn())('/api/v1/decks/someone-elses');

    expect(fetch).toHaveBeenCalledTimes(1);
  });
});
