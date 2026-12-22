import { apiBaseUrl, FareApiError } from './fareHistory'
import type { CollectRun, CollectRunsResponse } from './types'

export type CollectRunWindow = {
  origin: string
  destination: string
  from_date: string
  to_date: string
}

export function buildCollectRunsUrl(trackedRouteId: number, base = apiBaseUrl()): string {
  const params = new URLSearchParams({ tracked_route_id: String(trackedRouteId) })
  return `${base}/v1/collect-runs?${params.toString()}`
}

export function buildCollectRunsWindowUrl(window: CollectRunWindow, base = apiBaseUrl()): string {
  const params = new URLSearchParams({
    origin: window.origin.trim().toUpperCase(),
    destination: window.destination.trim().toUpperCase(),
    from_date: window.from_date,
    to_date: window.to_date,
  })
  return `${base}/v1/collect-runs?${params.toString()}`
}

export function buildAllCollectRunsUrl(base = apiBaseUrl()): string {
  return `${base}/v1/collect-runs`
}

async function readCollectRuns(url: string, init?: RequestInit): Promise<CollectRun[]> {
  let response: Response
  try {
    response = await fetch(url, {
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

export async function fetchCollectRuns(
  trackedRouteId: number,
  init?: RequestInit,
): Promise<CollectRun[]> {
  return readCollectRuns(buildCollectRunsUrl(trackedRouteId), init)
}

export async function fetchCollectRunsForWindow(
  window: CollectRunWindow,
  init?: RequestInit,
): Promise<CollectRun[]> {
  return readCollectRuns(buildCollectRunsWindowUrl(window), init)
}

export async function fetchAllCollectRuns(init?: RequestInit): Promise<CollectRun[]> {
  return readCollectRuns(buildAllCollectRunsUrl(), init)
}
