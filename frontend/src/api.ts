import type {
  Flight,
  FlightInput,
  Passenger,
  PassengerInput,
  Reservation,
  ReservationInput,
} from './types';

/** Kod błędu, gdy rekord został w międzyczasie zmieniony przez kogoś innego (blokowanie optymistyczne). */
export const STALE_VERSION = 'STALE_VERSION';

export function isStaleVersion(error: unknown): boolean {
  return error instanceof ApiError && error.code === STALE_VERSION;
}

/** Błąd z backendu (format RFC 9457 problem+json, z opcjonalnymi błędami pól). */
export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly fieldErrors: Record<string, string> = {},
    readonly code?: string,
  ) {
    super(message);
  }
}

async function request<T>(method: string, url: string, body?: unknown): Promise<T> {
  let response: Response;
  try {
    response = await fetch(`/api${url}`, {
      method,
      headers: body !== undefined ? { 'Content-Type': 'application/json' } : undefined,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError('Brak połączenia z serwerem', 0);
  }

  if (!response.ok) {
    let problem: { detail?: string; errors?: Record<string, string>; code?: string } = {};
    try {
      problem = await response.json();
    } catch {
      // odpowiedź bez treści JSON
    }
    throw new ApiError(problem.detail ?? `Błąd serwera (${response.status})`, response.status, problem.errors, problem.code);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return response.json() as Promise<T>;
}

function crud<T, I>(path: string) {
  return {
    list: () => request<T[]>('GET', path),
    get: (id: number) => request<T>('GET', `${path}/${id}`),
    create: (input: I) => request<T>('POST', path, input),
    update: (id: number, input: I) => request<T>('PUT', `${path}/${id}`, input),
    remove: (id: number) => request<void>('DELETE', `${path}/${id}`),
  };
}

export const api = {
  flights: crud<Flight, FlightInput>('/flights'),
  passengers: crud<Passenger, PassengerInput>('/passengers'),
  reservations: crud<Reservation, ReservationInput>('/reservations'),
};
