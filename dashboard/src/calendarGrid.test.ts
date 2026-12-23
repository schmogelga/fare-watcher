import { describe, expect, it } from 'vitest'
import {
  addCalendarMonths,
  formatMonthLabel,
  monthGrid,
  monthsCoveringDates,
  parseIsoYearMonth,
} from './calendarGrid'

describe('monthsCoveringDates', () => {
  it('lists every month from the first loaded date through the last', () => {
    expect(monthsCoveringDates(['2027-09-10', '2027-11-01', '2027-09-17'])).toEqual([
      { year: 2027, month: 9 },
      { year: 2027, month: 10 },
      { year: 2027, month: 11 },
    ])
  })

  it('keeps a single month when every date falls in that month', () => {
    expect(monthsCoveringDates(['2027-09-10', '2027-09-17'])).toEqual([
      { year: 2027, month: 9 },
    ])
  })

  it('returns no months when no ISO dates are loaded', () => {
    expect(monthsCoveringDates([])).toEqual([])
    expect(monthsCoveringDates(['10/09/2027'])).toEqual([])
  })
})

describe('monthGrid', () => {
  it('builds a Monday-first September 2027 grid', () => {
    const weeks = monthGrid({ year: 2027, month: 9 })
    expect(weeks[0]).toEqual([
      null,
      null,
      '2027-09-01',
      '2027-09-02',
      '2027-09-03',
      '2027-09-04',
      '2027-09-05',
    ])
    expect(weeks.at(-1)?.includes('2027-09-30')).toBe(true)
    expect(weeks.flat().filter(Boolean)).toHaveLength(30)
  })
})

describe('calendar month helpers', () => {
  it('steps across a year boundary', () => {
    expect(addCalendarMonths({ year: 2027, month: 12 }, 1)).toEqual({
      year: 2028,
      month: 1,
    })
    expect(addCalendarMonths({ year: 2028, month: 1 }, -1)).toEqual({
      year: 2027,
      month: 12,
    })
  })

  it('labels a month in English', () => {
    expect(formatMonthLabel({ year: 2027, month: 9 })).toBe('September 2027')
    expect(parseIsoYearMonth('2027-09-10')).toEqual({ year: 2027, month: 9 })
  })
})
