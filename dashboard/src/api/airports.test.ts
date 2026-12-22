import { describe, expect, it } from 'vitest'
import { airportLabel, buildAirportsUrl, filterAirports } from './airports'
import type { Airport } from './types'

const catalog: Airport[] = [
  { iata: 'POA', city: 'Porto Alegre' },
  { iata: 'LIS', city: 'Lisbon' },
  { iata: 'OPO', city: 'Porto' },
  { iata: 'FLN', city: 'Florianopolis' },
]

describe('buildAirportsUrl', () => {
  it('omits q when the query is blank', () => {
    expect(buildAirportsUrl('  ', 'http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/airports',
    )
  })

  it('encodes q when present', () => {
    expect(buildAirportsUrl('lis', 'http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/airports?q=lis',
    )
  })
})

describe('filterAirports', () => {
  it('matches IATA or city case-insensitively', () => {
    expect(filterAirports(catalog, 'lis').map((airport) => airport.iata)).toEqual([
      'LIS',
      'FLN',
    ])
    expect(filterAirports(catalog, 'Lisbon').map((airport) => airport.iata)).toEqual(['LIS'])
    expect(filterAirports(catalog, 'porto').map((airport) => airport.iata)).toEqual([
      'POA',
      'OPO',
    ])
  })

  it('returns the full catalog for a blank query', () => {
    expect(filterAirports(catalog, '  ')).toHaveLength(catalog.length)
  })
})

describe('airportLabel', () => {
  it('joins IATA and city', () => {
    expect(airportLabel(catalog[1])).toBe('LIS — Lisbon')
  })
})
