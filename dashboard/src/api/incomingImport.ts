import { apiBaseUrl, FareApiError } from './fareHistory'
import type { IncomingImportResponse } from './types'

export function buildImportUrl(base = apiBaseUrl()): string {
  return `${base}/v1/import`
}

export async function postIncomingImport(init?: RequestInit): Promise<IncomingImportResponse> {
  const url = buildImportUrl()
  let response: Response
  try {
    response = await fetch(url, {
      ...init,
      method: 'POST',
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

  return JSON.parse(text) as IncomingImportResponse
}
