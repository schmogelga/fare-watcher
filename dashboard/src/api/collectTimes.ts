import { apiBaseUrl, FareApiError } from './fareHistory'
import type { CollectTimesResponse } from './types'

export function normalizeCollectTime(value: string): string {
  const trimmed = value.trim()
  if (/^\d{2}:\d{2}/.test(trimmed)) {
    return trimmed.slice(0, 5)
  }
  return trimmed
}

export function buildCollectTimesUrl(base = apiBaseUrl()): string {
  return `${base}/v1/collect-times`
}

export function buildDeleteCollectTimeUrl(time: string, base = apiBaseUrl()): string {
  const params = new URLSearchParams({ time })
  return `${buildCollectTimesUrl(base)}?${params.toString()}`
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

export async function fetchCollectTimes(init?: RequestInit): Promise<CollectTimesResponse> {
  let response: Response
  try {
    response = await fetch(buildCollectTimesUrl(), {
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
  time: string,
  init?: RequestInit,
): Promise<CollectTimesResponse> {
  let response: Response
  try {
    response = await fetch(buildCollectTimesUrl(), {
      ...init,
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        ...(init?.headers ?? {}),
      },
      body: JSON.stringify({ time: normalizeCollectTime(time) }),
    })
  } catch (cause) {
    throw new FareApiError(0, cause instanceof Error ? cause.message : 'Network error')
  }
  return readJson<CollectTimesResponse>(response)
}

export async function deleteCollectTime(
  time: string,
  init?: RequestInit,
): Promise<CollectTimesResponse> {
  let response: Response
  try {
    response = await fetch(buildDeleteCollectTimeUrl(time), {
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
