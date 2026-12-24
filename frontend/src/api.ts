export const API_URL: string = import.meta.env.VITE_API_URL ?? 'http://localhost:8080';

export type User = { id: string; name: string; email: string; role: 'FAN' | 'ADMIN' };
export type Session = { token: string; user: User };

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

// The login token is kept in localStorage. Match data is never stored there.
const KEY = 'krikbuzz.session';
export function loadSession(): Session | null {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? 'null');
  } catch {
    return null;
  }
}
export function saveSession(session: Session | null) {
  try {
    if (session) localStorage.setItem(KEY, JSON.stringify(session));
    else localStorage.removeItem(KEY);
  } catch {
    // private browsing: the session lasts until the tab closes
  }
}

export async function api<T>(path: string, body?: unknown): Promise<T> {
  const token = loadSession()?.token;
  let response: Response;
  try {
    response = await fetch(`${API_URL}/api${path}`, {
      method: body === undefined ? 'GET' : 'POST',
      headers: {
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, 'Cannot reach the server. Check your connection and try again.');
  }
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    // An expired token: sign out so the user can sign in again.
    if (response.status === 401 && token && !path.startsWith('/auth')) {
      saveSession(null);
      window.dispatchEvent(new Event('signed-out'));
    }
    throw new ApiError(response.status, data.error ?? 'Request failed');
  }
  return data as T;
}
