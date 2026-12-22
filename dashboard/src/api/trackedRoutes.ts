import { apiBaseUrl, FareApiError } from './fareHistory'
import type {
  TrackedRoute,
  TrackedRouteDeleteResponse,
  TrackedRouteRequest,
  TrackedRoutesResponse,
} from './types'

export function buildTrackedRoutesUrl(base = apiBaseUrl()): string {
  return `${base}/v1/tracked-routes`
}

async function readJson<T>(response: Response): Promise<T> {
  const text = await response.text()
  if (!response.ok) {
    let message = text
    try {
      const parsed = JSON.parse(text) as { error?: string }
      if (parsed.error) {
        message = parsed.error
      }
    } catch {
      // keep raw text
    }
    throw new FareApiError(response.status, message)
  }
  return JSON.parse(text) as T
}

export async function fetchTrackedRoutes(init?: RequestInit): Promise<TrackedRoute[]> {
  let response: Response
  try {
    response = await fetch(buildTrackedRoutesUrl(), {
      ...init,
      method: 'GET',
      headers: {
        Accept: 'application/json',
        ...(init?.headers ?? {}),
      },
    })
  } catch (cause) {
    throw new FareApiError(0, cause instanceof Error ? cause.message : 'Network error')
  }
  const body = await readJson<TrackedRoutesResponse>(response)
  return body.tracked_routes
}

export async function postTrackedRoute(
  request: TrackedRouteRequest,
  init?: RequestInit,
): Promise<TrackedRoute> {
  let response: Response
  try {
    response = await fetch(buildTrackedRoutesUrl(), {
      ...init,
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        ...(init?.headers ?? {}),
      },
      body: JSON.stringify({
        origin: request.origin.trim().toUpperCase(),
        destination: request.destination.trim().toUpperCase(),
        from_date: request.from_date,
        to_date: request.to_date,
      }),
    })
  } catch (cause) {
    throw new FareApiError(0, cause instanceof Error ? cause.message : 'Network error')
  }
  return readJson<TrackedRoute>(response)
}

export function buildDeleteTrackedRouteUrl(id: number, base = apiBaseUrl()): string {
  const params = new URLSearchParams({ id: String(id) })
  return `${buildTrackedRoutesUrl(base)}?${params.toString()}`
}

export async function deleteTrackedRoute(
  id: number,
  init?: RequestInit,
): Promise<TrackedRouteDeleteResponse> {
  let response: Response
  try {
    response = await fetch(buildDeleteTrackedRouteUrl(id), {
      ...init,
      method: 'DELETE',
      headers: {
        Accept: 'application/json',
        ...(init?.headers ?? {}),
      },
    })
  } catch (cause) {
    throw new FareApiError(0, cause instanceof Error ? cause.message : 'Network error')
  }
  return readJson<TrackedRouteDeleteResponse>(response)
}
