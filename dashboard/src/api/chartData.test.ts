import { describe, expect, it } from 'vitest'
import { seriesToChartRows } from './chartData'
import type { SeriesPoint } from './types'

describe('seriesToChartRows', () => {
  it('pivots series into one row per calendar day', () => {
    const series: SeriesPoint[] = [
      {
        departure_date: '2027-09-10',
        calendar_day: '2026-12-01',
        min_price: 900,
        currency: 'BRL',
      },
      {
        departure_date: '2027-09-17',
        calendar_day: '2026-12-01',
        min_price: 850,
        currency: 'BRL',
      },
      {
        departure_date: '2027-09-10',
        calendar_day: '2026-12-02',
        min_price: 880,
        currency: 'BRL',
      },
    ]

    const rows = seriesToChartRows(series, ['2027-09-10', '2027-09-17'])
    expect(rows).toEqual([
      {
        calendar_day: '2026-12-01',
        '2027-09-10': 900,
        '2027-09-17': 850,
      },
      {
        calendar_day: '2026-12-02',
        '2027-09-10': 880,
        '2027-09-17': null,
      },
    ])
  })
})
