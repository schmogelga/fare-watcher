import { apiBaseUrl, FareApiError } from './fareHistory'
import type { CollectTimesResponse } from './types'

export function normalizeCollectTime(value: string): string {
  const trimmed = value.trim()
  if (/^\d{2}:\d{2}/.test(trimmed)) {
    return trimmed.slice(0, 5)
  }
  return trimmed
}

export function buildCollectTimesUrl(trackedRouteId: number, base = apiBaseUrl()): string {
  const params = new URLSearchParams({ tracked_route_id: String(trackedRouteId) })
  return `${base}/v1/collect-times?${params.toString()}`
}

export function buildDeleteCollectTimeUrl(
  trackedRouteId: number,
  time: string,
  base = apiBaseUrl(),
): string {
  const params = new URLSearchParams({
    tracked_route_id: String(trackedRouteId),
    time,
  })
  return `${apiBaseUrlPath(base)}?${params.toString()}`
}

function apiBaseUrlPath(base: string): string {
  return `${base}/v1/collect-times`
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

export async function fetchCollectTimes(
  trackedRouteId: number,
  init?: RequestInit,
): Promise<CollectTimesResponse> {
  let response: Response
  try {
    response = await fetch(buildCollectTimesUrl(trackedRouteId), {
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
  return readJson<CollectTimesResponse>(response)
}

export async function postCollectTime(
  trackedRouteId: number,
  time: string,
  init?: RequestInit,
): Promise<CollectTimesResponse> {
  let response: Response
  try {
    response = await fetch(`${apiBaseUrl()}/v1/collect-times`, {
      ...init,
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        ...(init?.headers ?? {}),
      },
      body: JSON.stringify({
        tracked_route_id: trackedRouteId,
        time: normalizeCollectTime(time),
      }),
    })
  } catch (cause) {
    throw new FareApiError(0, cause instanceof Error ? cause.message : 'Network error')
  }
  return readJson<CollectTimesResponse>(response)
}

export async function patchCollectTime(
  trackedRouteId: number,
  from: string,
  to: string,
  init?: RequestInit,
): Promise<CollectTimesResponse> {
  let response: Response
  try {
    response = await fetch(`${apiBaseUrl()}/v1/collect-times`, {
      ...init,
      method: 'PATCH',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        ...(init?.headers ?? {}),
      },
      body: JSON.stringify({
        tracked_route_id: trackedRouteId,
        from: normalizeCollectTime(from),
        to: normalizeCollectTime(to),
      }),
    })
  } catch (cause) {
    throw new FareApiError(0, cause instanceof Error ? cause.message : 'Network error')
  }
  return readJson<CollectTimesResponse>(response)
}

export async function deleteCollectTime(
  trackedRouteId: number,
  time: string,
  init?: RequestInit,
): Promise<CollectTimesResponse> {
  let response: Response
  try {
    response = await fetch(buildDeleteCollectTimeUrl(trackedRouteId, time), {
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
  return readJson<CollectTimesResponse>(response)
}
