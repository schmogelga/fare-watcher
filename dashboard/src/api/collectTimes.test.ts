import { describe, expect, it } from 'vitest'
import {
  buildCollectTimesUrl,
  buildDeleteCollectTimeUrl,
  normalizeCollectTime,
} from './collectTimes'

describe('buildCollectTimesUrl', () => {
  it('calls the Core collect-times path', () => {
    expect(buildCollectTimesUrl('http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/collect-times',
    )
  })
})

describe('normalizeCollectTime', () => {
  it('keeps HH:mm and drops seconds from a time input', () => {
    expect(normalizeCollectTime('12:30')).toBe('12:30')
    expect(normalizeCollectTime('12:30:00')).toBe('12:30')
  })
})

describe('buildDeleteCollectTimeUrl', () => {
  it('deletes one Collect time by HH:mm', () => {
    expect(buildDeleteCollectTimeUrl('12:30', 'http://127.0.0.1:8080')).toBe(
      'http://127.0.0.1:8080/v1/collect-times?time=12%3A30',
    )
  })
})
