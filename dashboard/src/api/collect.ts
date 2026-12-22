import { apiBaseUrl, FareApiError } from './fareHistory'
import type { CollectImportedResponse, CollectRequest } from './types'

export function buildCollectUrl(base = apiBaseUrl()): string {
  return `${base}/v1/collect`
}

export async function postCollect(
  request: CollectRequest,
  init?: RequestInit,
): Promise<CollectImportedResponse> {
  const url = buildCollectUrl()
  let response: Response
  try {
    response = await fetch(url, {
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

  return JSON.parse(text) as CollectImportedResponse
}
