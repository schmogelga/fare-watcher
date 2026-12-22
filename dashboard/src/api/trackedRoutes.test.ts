import { describe, expect, it } from 'vitest'
import { buildTrackedRoutesUrl } from './trackedRoutes'

describe('buildTrackedRoutesUrl', () => {
  it('calls the Core tracked-routes path', () => {
    expect(buildTrackedRoutesUrl('http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/tracked-routes',
    )
  })
})
