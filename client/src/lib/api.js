export const API_BASE = '/api/v1';

async function request(url, { method = 'GET', body, headers, errorMessage } = {}) {
  const response = await fetch(url, {
    method,
    headers: body !== undefined ? { 'Content-Type': 'application/json', ...headers } : headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(errorMessage || payload.message || 'The request could not be completed');
  return payload;
}

export function jsonRequest(url, body) {
  return request(url, { method: 'POST', body });
}

export function getJson(url, errorMessage) {
  return request(url, { errorMessage });
}

// Wraps fetch with the app's CSRF header (required on every non-GET request)
// and redirects to the sign-in screen on an expired session (401).
//
// The server replaces the CSRF token whenever it signs the browser in again,
// as it does from the remember-me cookie after it restarts, so a page that was
// open across a restart holds a stale token. A change refused with 403 is
// therefore retried once with a fresh token: the server refused it before
// doing anything, so sending it again is safe.
export function createSecuredFetch(session, onUnauthenticated) {
  let csrf = { headerName: session.csrfHeaderName, token: session.csrfToken };

  function send(url, options) {
    const headers = new Headers(options.headers || {});
    if (options.method && options.method !== 'GET') headers.set(csrf.headerName, csrf.token);
    return fetch(url, { ...options, headers });
  }

  return async function securedFetch(url, options = {}) {
    let response = await send(url, options);
    if (response.status === 403 && options.method && options.method !== 'GET') {
      const fresh = await fetch(`${API_BASE}/auth/session`)
        .then((reply) => (reply.ok ? reply.json() : null)).catch(() => null);
      if (fresh?.authenticated && fresh.csrfToken) {
        csrf = { headerName: fresh.csrfHeaderName, token: fresh.csrfToken };
        response = await send(url, options);
      } else if (fresh && !fresh.authenticated) {
        onUnauthenticated();
      }
    }
    if (response.status === 401) onUnauthenticated();
    return response;
  };
}
