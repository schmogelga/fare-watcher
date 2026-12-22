import { describe, expect, it } from 'vitest'
import { buildImportUrl } from './incomingImport'

describe('buildImportUrl', () => {
  it('posts to the Core incoming import route', () => {
    expect(buildImportUrl('http://127.0.0.1:8080')).toBe('http://127.0.0.1:8080/v1/import')
  })
})
