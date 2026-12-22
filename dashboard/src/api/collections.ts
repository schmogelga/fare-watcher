import { apiBaseUrl, FareApiError } from './fareHistory'
import type {
  FareCollection,
  FareCollectionRowsResponse,
  FareCollectionsResponse,
  FareDeleteResponse,
} from './types'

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

export type CollectionIdentity = {
  source: string
  origin: string
  destination: string
  trip_type: string
  collected_at: string
}

export function collectionKey(collection: CollectionIdentity): string {
  return [
    collection.source,
    collection.origin,
    collection.destination,
    collection.trip_type,
    collection.collected_at,
  ].join('|')
}

export function buildCollectionRowsUrl(
  identity: CollectionIdentity,
  base = apiBaseUrl(),
): string {
  const params = new URLSearchParams()
  params.set('source', identity.source)
  params.set('origin', identity.origin.trim().toUpperCase())
  params.set('destination', identity.destination.trim().toUpperCase())
  params.set('trip_type', identity.trip_type)
  params.set('collected_at', identity.collected_at)
  return `${base}/v1/collections/rows?${params.toString()}`
}

export async function fetchCollectionRows(
  identity: CollectionIdentity,
  init?: RequestInit,
): Promise<FareCollectionRowsResponse> {
  const url = buildCollectionRowsUrl(identity)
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

  return JSON.parse(text) as FareCollectionRowsResponse
}

async function deleteJson(url: string, init?: RequestInit): Promise<FareDeleteResponse> {
  let response: Response
  try {
    response = await fetch(url, {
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

  return JSON.parse(text) as FareDeleteResponse
}

export function buildDeleteCollectionUrl(
  identity: CollectionIdentity,
  base = apiBaseUrl(),
): string {
  return buildCollectionRowsUrl(identity, base).replace('/v1/collections/rows?', '/v1/collections?')
}

export function buildDeleteFaresUrl(
  query: CollectionsQuery = {},
  base = apiBaseUrl(),
): string {
  const origin = query.origin?.trim().toUpperCase() ?? ''
  const destination = query.destination?.trim().toUpperCase() ?? ''
  if (origin.length === 0 && destination.length === 0) {
    return `${base}/v1/fares`
  }
  const params = new URLSearchParams()
  if (origin.length > 0) {
    params.set('origin', origin)
  }
  if (destination.length > 0) {
    params.set('destination', destination)
  }
  return `${base}/v1/fares?${params.toString()}`
}

export async function deleteCollection(
  identity: CollectionIdentity,
  init?: RequestInit,
): Promise<FareDeleteResponse> {
  return deleteJson(buildDeleteCollectionUrl(identity), init)
}

export async function deleteRouteFares(
  origin: string,
  destination: string,
  init?: RequestInit,
): Promise<FareDeleteResponse> {
  return deleteJson(buildDeleteFaresUrl({ origin, destination }), init)
}

export async function deleteAllFares(init?: RequestInit): Promise<FareDeleteResponse> {
  return deleteJson(buildDeleteFaresUrl(), init)
}
