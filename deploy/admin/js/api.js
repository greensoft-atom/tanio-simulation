// The only place that talks to the servers (D161). Tokens are kept in memory only: a reload of the page asks for the login again.

const BASE = '/api/v1';
/** The page isn't a game client: a version that is never too old for client.min-version. */
const CLIENT_VERSION = '999.0.0';

let session = null; // {accessToken, refreshToken, accountId}
let refreshing = null;
let whenLoggedOut = () => {};

/** An answer with an error: {error: {code, message}} of the API, or the HTTP status. */
export class ApiError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export function onLoggedOut(handler) {
  whenLoggedOut = handler;
}

export function isLoggedIn() {
  return session !== null;
}

export function myAccountId() {
  return session ? session.accountId : null;
}

export async function login(username, password) {
  const answer = await send('POST', '/auth/login',
    {username, password, clientVersion: CLIENT_VERSION, deviceInfo: 'admin web page'}, {auth: false});
  session = {accessToken: answer.accessToken, refreshToken: answer.refreshToken, accountId: answer.accountId};
  if (!rolesOf(answer.accessToken).includes('ADMIN')) {
    await logout();
    throw new ApiError(403, 'NOT_AN_ADMIN', 'This account is not an admin');
  }
}

/** The roles of an access token (a JWT; its middle part is base64url JSON). Only for a clear message: the API checks every call. */
function rolesOf(token) {
  try {
    const part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const payload = JSON.parse(atob(part + '='.repeat((4 - part.length % 4) % 4)));
    return Array.isArray(payload.roles) ? payload.roles : [];
  } catch (e) {
    return [];
  }
}

export async function logout() {
  try {
    if (session) {
      await send('POST', '/auth/logout', null, {});
    }
  } finally {
    session = null;
  }
}

/** GET of the admin API. @param query an object; empty values are left out */
export function get(path, query) {
  return send('GET', path + queryString(query), null, {});
}

/** POST or PUT of the admin API. @param key the Idempotency-Key, made when the form opened, or null */
export function change(method, path, body, key) {
  return send(method, path, body, {key});
}

/** A new Idempotency-Key: 32 hex characters (the API takes 8 to 64). */
export function newKey() {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
}

function queryString(query) {
  if (!query) {
    return '';
  }
  const parts = Object.keys(query)
    .filter(name => query[name] !== undefined && query[name] !== null && query[name] !== '')
    .map(name => encodeURIComponent(name) + '=' + encodeURIComponent(query[name]));
  return parts.length ? '?' + parts.join('&') : '';
}

async function send(method, path, body, {auth = true, key = null, again = false}) {
  if (!path.startsWith('/')) {
    throw new Error('A path of the API begins with /');
  }
  const headers = {Accept: 'application/json'};
  if (body !== null && body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (auth) {
    if (!session) {
      throw new ApiError(401, 'AUTH_REQUIRED', 'Please log in');
    }
    headers.Authorization = 'Bearer ' + session.accessToken;
  }
  if (key) {
    headers['Idempotency-Key'] = key;
  }
  const response = await fetch(BASE + path, {
    method,
    headers,
    body: body === null || body === undefined ? undefined : JSON.stringify(body),
    credentials: 'omit',
    cache: 'no-store',
    redirect: 'error',
  });
  if (response.status === 401 && auth && !again) {
    await refresh();
    return send(method, path, body, {auth, key, again: true});
  }
  const text = await response.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch (e) {
    json = null;
  }
  if (!response.ok) {
    const error = json && json.error ? json.error : {};
    throw new ApiError(response.status, error.code || 'HTTP_' + response.status, error.message || response.statusText || 'No answer');
  }
  return json;
}

/** One refresh at a time; the requests that got 401 wait for it (http-api.md, rules for the client). */
function refresh() {
  if (!session) {
    return Promise.reject(new ApiError(401, 'AUTH_REQUIRED', 'Please log in'));
  }
  if (!refreshing) {
    refreshing = (async () => {
      try {
        const answer = await send('POST', '/auth/refresh', {refreshToken: session.refreshToken, clientVersion: CLIENT_VERSION},
          {auth: false});
        session = {accessToken: answer.accessToken, refreshToken: answer.refreshToken, accountId: answer.accountId};
      } catch (e) {
        // Only "this refresh token is no good" ends the session (http-api.md); a server that is down or restarting (a deploy) is
        // tried again with the same token at the next request.
        if (e instanceof ApiError && (e.status === 401 || e.status === 403)) {
          session = null;
          whenLoggedOut();
        }
        throw e;
      } finally {
        refreshing = null;
      }
    })();
  }
  return refreshing;
}
