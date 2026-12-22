import { describe, expect, it } from 'vitest'
import { isKnownRoute } from './catalog'
import type { Airport } from './api/types'

const catalog: Airport[] = [
  { iata: 'POA', city: 'Porto Alegre' },
  { iata: 'LIS', city: 'Lisbon' },
]

describe('isKnownRoute', () => {
  it('accepts catalog IATA codes', () => {
    expect(isKnownRoute(catalog, 'poa', 'LIS')).toBe(true)
  })

  it('rejects unknown airports', () => {
    expect(isKnownRoute(catalog, 'POA', 'XXX')).toBe(false)
    expect(isKnownRoute([], 'POA', 'LIS')).toBe(false)
  })
})
