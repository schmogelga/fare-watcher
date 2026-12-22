import { describe, expect, it } from 'vitest'
import { buildDeparturesUrl } from './fareDepartures'

describe('buildDeparturesUrl', () => {
  it('uppercases the route and hits the inventory endpoint', () => {
    expect(
      buildDeparturesUrl(
        { origin: 'poa', destination: 'lis' },
        'http://127.0.0.1:8080',
      ),
    ).toBe('http://127.0.0.1:8080/v1/fares/departures?origin=POA&destination=LIS')
  })
})
