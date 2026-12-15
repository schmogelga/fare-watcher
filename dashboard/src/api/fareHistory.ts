import { FareApiError, type FareHistoryResponse } from './types'

export { FareApiError }

/**
 * Base URL for Core HTTP API.
 * - Empty / relative `/api` uses the Vite dev proxy to localhost:8080.
 * - Override with `VITE_API_BASE_URL` (e.g. `http://127.0.0.1:8080`).
 */
export function apiBaseUrl(): string {
  const fromEnv = import.meta.env.VITE_API_BASE_URL as string | undefined
  if (fromEnv && fromEnv.trim().length > 0) {
    return fromEnv.replace(/\/$/, '')
  }
  return '/api'
}

export type FareHistoryQuery = {
  origin: string
  destination: string
  departureDates: string[]
}

export function buildHistoryUrl(query: FareHistoryQuery, base = apiBaseUrl()): string {
  const params = new URLSearchParams()
  params.set('origin', query.origin.trim().toUpperCase())
  params.set('destination', query.destination.trim().toUpperCase())
  for (const date of query.departureDates) {
    params.append('departure_date', date)
  }
  return `${base}/v1/fares/history?${params.toString()}`
}

export async function fetchFareHistory(
  query: FareHistoryQuery,
  init?: RequestInit,
): Promise<FareHistoryResponse> {
  const url = buildHistoryUrl(query)
  let response: Response
  try {
    response = await fetch(url, {
      ...init,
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

  return JSON.parse(text) as FareHistoryResponse
}
