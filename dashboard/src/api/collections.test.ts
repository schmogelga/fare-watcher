import { describe, expect, it } from 'vitest'
import {
  buildCollectionRowsUrl,
  buildCollectionsUrl,
  buildDeleteCollectionUrl,
  buildDeleteFaresUrl,
} from './collections'

describe('buildCollectionsUrl', () => {
  it('lists every collection when the route filter is empty', () => {
    expect(buildCollectionsUrl({}, 'http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/collections',
    )
  })

  it('uppercases a complete route filter', () => {
    expect(
      buildCollectionsUrl({ origin: 'poa', destination: 'lis' }, 'http://127.0.0.1:8080'),
    ).toBe('http://127.0.0.1:8080/v1/collections?origin=POA&destination=LIS')
  })
})

describe('buildCollectionRowsUrl', () => {
  it('sends the full snapshot identity', () => {
    expect(
      buildCollectionRowsUrl(
        {
          source: 'playwright-generic',
          origin: 'poa',
          destination: 'lis',
          trip_type: 'one_way',
          collected_at: '2026-12-15T14:30:00Z',
        },
        'http://127.0.0.1:8080',
      ),
    ).toBe(
      'http://127.0.0.1:8080/v1/collections/rows?source=playwright-generic&origin=POA&destination=LIS&trip_type=one_way&collected_at=2026-12-15T14%3A30%3A00Z',
    )
  })
})

describe('buildDeleteCollectionUrl', () => {
  it('sends the full snapshot identity', () => {
    expect(
      buildDeleteCollectionUrl(
        {
          source: 'playwright-generic',
          origin: 'poa',
          destination: 'lis',
          trip_type: 'one_way',
          collected_at: '2026-12-15T14:30:00Z',
        },
        'http://127.0.0.1:8080',
      ),
    ).toBe(
      'http://127.0.0.1:8080/v1/collections?source=playwright-generic&origin=POA&destination=LIS&trip_type=one_way&collected_at=2026-12-15T14%3A30%3A00Z',
    )
  })
})

describe('buildDeleteFaresUrl', () => {
  it('deletes every fare price when the route is omitted', () => {
    expect(buildDeleteFaresUrl({}, 'http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/fares',
    )
  })

  it('uppercases a complete route', () => {
    expect(
      buildDeleteFaresUrl({ origin: 'poa', destination: 'lis' }, 'http://127.0.0.1:8080'),
    ).toBe('http://127.0.0.1:8080/v1/fares?origin=POA&destination=LIS')
  })
})
