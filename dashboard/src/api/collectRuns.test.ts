import { describe, expect, it } from 'vitest'
import {
  buildAllCollectRunsUrl,
  buildCollectRunsUrl,
  buildCollectRunsWindowUrl,
} from './collectRuns'

describe('buildCollectRunsUrl', () => {
  it('asks Core for Collect runs of one tracked route', () => {
    expect(buildCollectRunsUrl(4, 'http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/collect-runs?tracked_route_id=4',
    )
  })
})

describe('buildCollectRunsWindowUrl', () => {
  it('asks Core for Collect runs of a route window after tracking is gone', () => {
    expect(
      buildCollectRunsWindowUrl(
        {
          origin: 'poa',
          destination: 'lis',
          from_date: '2027-09-10',
          to_date: '2027-09-17',
        },
        'http://127.0.0.1:8080',
      ),
    ).toBe(
      'http://127.0.0.1:8080/v1/collect-runs?origin=POA&destination=LIS&from_date=2027-09-10&to_date=2027-09-17',
    )
  })
})

describe('buildAllCollectRunsUrl', () => {
  it('asks Core for every Collect run', () => {
    expect(buildAllCollectRunsUrl('http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/collect-runs',
    )
  })
})
