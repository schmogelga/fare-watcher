import { apiBaseUrl } from './fareHistory'
import { FareApiError, type Airport, type AirportsResponse } from './types'

export function buildAirportsUrl(query?: string, base = apiBaseUrl()): string {
  const trimmed = query?.trim() ?? ''
  if (trimmed.length === 0) {
    return `${base}/v1/airports`
  }
  const params = new URLSearchParams()
  params.set('q', trimmed)
  return `${base}/v1/airports?${params.toString()}`
}

export function filterAirports(airports: Airport[], query: string): Airport[] {
  const needle = query.trim().toLowerCase()
  if (needle.length === 0) {
    return airports
  }
  return airports.filter(
    (airport) =>
      airport.iata.toLowerCase().includes(needle) ||
      airport.city.toLowerCase().includes(needle),
  )
}

export function airportLabel(airport: Airport): string {
  return `${airport.iata} — ${airport.city}`
}

export async function fetchAirports(init?: RequestInit): Promise<Airport[]> {
  const url = buildAirportsUrl()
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

  const body = JSON.parse(text) as AirportsResponse
  return Array.isArray(body.airports) ? body.airports : []
}
