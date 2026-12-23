import { describe, expect, it } from 'vitest'
import {
  formatDatesInText,
  formatDisplayDate,
  formatDisplayTimestamp,
  formatRouteWindow,
} from './displayDates'

describe('formatDisplayDate', () => {
  it('prints an ISO date as dd/mm/aaaa', () => {
    expect(formatDisplayDate('2027-09-10')).toBe('10/09/2027')
  })

  it('leaves a value that is not an ISO date unchanged', () => {
    expect(formatDisplayDate('10:00')).toBe('10:00')
  })
})

describe('formatDisplayTimestamp', () => {
  it('prints an ISO timestamp as dd/mm/aaaa HH:mm in America/Sao_Paulo', () => {
    expect(formatDisplayTimestamp('2026-12-15T14:30:00Z')).toBe('15/12/2026 11:30')
    expect(formatDisplayTimestamp('2026-12-12T09:00:00Z')).toBe('12/12/2026 06:00')
  })
})

describe('formatDatesInText', () => {
  it('rewrites ISO timestamps and dates inside a scraper log', () => {
    expect(
      formatDatesInText(
        'POA-LIS 2027-09-10 2027-09-17 opened the page\nstarted 2026-12-15T14:30:00Z',
      ),
    ).toBe('POA-LIS 10/09/2027 17/09/2027 opened the page\nstarted 15/12/2026 11:30')
  })
})

describe('formatRouteWindow', () => {
  it('prints the tracked window with dd/mm/aaaa dates', () => {
    expect(
      formatRouteWindow({
        origin: 'POA',
        destination: 'LIS',
        from_date: '2027-09-10',
        to_date: '2027-09-17',
      }),
    ).toBe('POA → LIS (10/09/2027 → 17/09/2027)')
  })
})
