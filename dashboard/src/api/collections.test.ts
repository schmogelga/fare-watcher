import { describe, expect, it } from 'vitest'
import { buildCollectionsUrl } from './collections'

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
