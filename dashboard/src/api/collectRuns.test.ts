import { describe, expect, it } from 'vitest'
import { buildCollectRunsUrl } from './collectRuns'

describe('buildCollectRunsUrl', () => {
  it('asks Core for Collect runs of one tracked route', () => {
    expect(buildCollectRunsUrl(4, 'http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/collect-runs?tracked_route_id=4',
    )
  })
})
