import { describe, expect, it } from 'vitest'
import { buildCollectUrl } from './collect'

describe('buildCollectUrl', () => {
  it('posts to the Core collect route', () => {
    expect(buildCollectUrl('http://127.0.0.1:8080')).toBe('http://127.0.0.1:8080/v1/collect')
  })
})
