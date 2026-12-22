import { apiBaseUrl, FareApiError } from './fareHistory'
import type { FareCollection, FareCollectionsResponse } from './types'

export type CollectionsQuery = {
  origin?: string
  destination?: string
}

export function buildCollectionsUrl(query: CollectionsQuery = {}, base = apiBaseUrl()): string {
  const origin = query.origin?.trim().toUpperCase() ?? ''
  const destination = query.destination?.trim().toUpperCase() ?? ''
  if (origin.length === 0 && destination.length === 0) {
    return `${base}/v1/collections`
  }
  const params = new URLSearchParams()
  if (origin.length > 0) {
    params.set('origin', origin)
  }
  if (destination.length > 0) {
    params.set('destination', destination)
  }
  return `${base}/v1/collections?${params.toString()}`
}

export async function fetchCollections(
  query: CollectionsQuery = {},
  init?: RequestInit,
): Promise<FareCollection[]> {
  const url = buildCollectionsUrl(query)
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

  const body = JSON.parse(text) as FareCollectionsResponse
  return Array.isArray(body.collections) ? body.collections : []
}
