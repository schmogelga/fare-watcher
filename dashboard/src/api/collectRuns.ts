import { apiBaseUrl, FareApiError } from './fareHistory'
import type { CollectRun, CollectRunsResponse } from './types'

export function buildCollectRunsUrl(trackedRouteId: number, base = apiBaseUrl()): string {
  const params = new URLSearchParams({ tracked_route_id: String(trackedRouteId) })
  return `${base}/v1/collect-runs?${params.toString()}`
}

export async function fetchCollectRuns(
  trackedRouteId: number,
  init?: RequestInit,
): Promise<CollectRun[]> {
  let response: Response
  try {
    response = await fetch(buildCollectRunsUrl(trackedRouteId), {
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

  const body = JSON.parse(text) as CollectRunsResponse
  return body.runs
}
