import { describe, expect, it } from 'vitest'
import {
  datesInInclusiveRange,
  isInvertedRange,
  isValidInclusiveRange,
  parseDisplayDate,
} from './dateRange'

describe('inclusive departure window', () => {
  it('rejects a start after the end', () => {
    expect(isInvertedRange({ start: '2027-09-17', end: '2027-09-10' })).toBe(true)
    expect(isValidInclusiveRange({ start: '2027-09-17', end: '2027-09-10' })).toBe(false)
  })

  it('accepts a single-day inclusive window', () => {
    expect(isValidInclusiveRange({ start: '2027-09-10', end: '2027-09-10' })).toBe(true)
  })

  it('keeps stored dates inside the inclusive window', () => {
    expect(
      datesInInclusiveRange(['2027-09-10', '2027-09-17', '2027-10-01'], {
        start: '2027-09-10',
        end: '2027-09-17',
      }),
    ).toEqual(['2027-09-10', '2027-09-17'])
  })

  it('returns no dates for an inverted or incomplete range', () => {
    expect(
      datesInInclusiveRange(['2027-09-10'], { start: '2027-09-17', end: '2027-09-10' }),
    ).toEqual([])
    expect(datesInInclusiveRange(['2027-09-10'], { start: '', end: '2027-09-17' })).toEqual([])
  })

  it('reads a typed dd/mm/aaaa date as ISO', () => {
    expect(parseDisplayDate('10/09/2027')).toBe('2027-09-10')
    expect(parseDisplayDate('2027-09-10')).toBe('2027-09-10')
    expect(parseDisplayDate('31/02/2027')).toBeNull()
    expect(parseDisplayDate('09/10/2027')).toBe('2027-10-09')
  })
})
