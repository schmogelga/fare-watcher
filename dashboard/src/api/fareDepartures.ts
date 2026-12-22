import { apiBaseUrl, FareApiError } from './fareHistory'
import type { FareDeparturesResponse } from './types'

export type FareDeparturesQuery = {
  origin: string
  destination: string
}

export function buildDeparturesUrl(query: FareDeparturesQuery, base = apiBaseUrl()): string {
  const params = new URLSearchParams()
  params.set('origin', query.origin.trim().toUpperCase())
  params.set('destination', query.destination.trim().toUpperCase())
  return `${base}/v1/fares/departures?${params.toString()}`
}

export async function fetchFareDepartures(
  query: FareDeparturesQuery,
  init?: RequestInit,
): Promise<FareDeparturesResponse> {
  const url = buildDeparturesUrl(query)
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

  return JSON.parse(text) as FareDeparturesResponse
}
