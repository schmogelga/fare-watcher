import { describe, expect, it } from 'vitest'
import {
  assignDepartureDateColors,
  chartLineColor,
  chartLineDot,
  chartLineZIndex,
  CRITERIA_CHART_LINE_Z_INDEX,
  DEFAULT_CHART_LINE_COLOR,
  DEFAULT_CHART_LINE_Z_INDEX,
  DEPARTURE_RANK_COLORS,
  departureDateStats,
} from './departureDateColors'
import type { SeriesPoint } from './types'

function point(
  departure_date: string,
  calendar_day: string,
  min_price: number,
): SeriesPoint {
  return { departure_date, calendar_day, min_price, currency: 'BRL' }
}

describe('departureDateStats', () => {
  it('averages loaded min prices per departure date', () => {
    const series = [
      point('2027-09-10', '2026-12-01', 920),
      point('2027-09-10', '2026-12-02', 880),
      point('2027-09-17', '2026-12-01', 810),
      point('2027-09-17', '2026-12-02', 795),
    ]

    expect(departureDateStats(series, ['2027-09-10', '2027-09-17'])).toEqual([
      { departure_date: '2027-09-10', average: 900, minPrice: 880 },
      { departure_date: '2027-09-17', average: 802.5, minPrice: 795 },
    ])
  })
})

describe('assignDepartureDateColors', () => {
  it('paints the lowest-price date blue and remaining dates by average rank', () => {
    const series = [
      point('2027-09-10', '2026-12-01', 920),
      point('2027-09-10', '2026-12-02', 880),
      point('2027-09-17', '2026-12-01', 810),
      point('2027-09-17', '2026-12-02', 795),
    ]

    expect(assignDepartureDateColors(series, ['2027-09-10', '2027-09-17'])).toEqual({
      '2027-09-10': 'green',
      '2027-09-17': 'blue',
    })
  })

  it('colors only the dates that exist when fewer than the color counts', () => {
    const series = [point('2027-09-10', '2026-12-01', 500)]
    expect(assignDepartureDateColors(series, ['2027-09-10'])).toEqual({
      '2027-09-10': 'blue',
    })
  })

  it('applies blue before green and green before red when a date qualifies for more than one color', () => {
    const dates = [
      '2027-09-01',
      '2027-09-02',
      '2027-09-03',
      '2027-09-04',
      '2027-09-05',
      '2027-09-06',
      '2027-09-07',
    ]
    const averages: Record<string, number> = {
      '2027-09-01': 30,
      '2027-09-02': 20,
      '2027-09-03': 40,
      '2027-09-04': 70,
      '2027-09-05': 60,
      '2027-09-06': 10,
      '2027-09-07': 50,
    }
    const series = dates.flatMap((date) => [
      point(date, '2026-12-01', averages[date]!),
      point(date, '2026-12-02', averages[date]!),
    ])
    series.push(point('2027-09-06', '2026-12-03', 5))

    expect(assignDepartureDateColors(series, dates)).toEqual({
      '2027-09-01': 'green',
      '2027-09-02': 'green',
      '2027-09-03': null,
      '2027-09-04': 'red',
      '2027-09-05': 'red',
      '2027-09-06': 'blue',
      '2027-09-07': 'red',
    })
  })

  it('breaks average and lowest-price ties with the earliest departure date', () => {
    const dates = [
      '2027-09-01',
      '2027-09-02',
      '2027-09-03',
      '2027-09-04',
      '2027-09-05',
      '2027-09-06',
      '2027-09-07',
      '2027-09-08',
      '2027-09-09',
      '2027-09-10',
      '2027-09-11',
    ]
    const series = [
      point('2027-09-01', '2026-12-01', 80),
      point('2027-09-02', '2026-12-01', 80),
      point('2027-09-03', '2026-12-01', 90),
      point('2027-09-04', '2026-12-01', 90),
      point('2027-09-05', '2026-12-01', 90),
      point('2027-09-06', '2026-12-01', 90),
      point('2027-09-07', '2026-12-01', 150),
      point('2027-09-08', '2026-12-01', 150),
      point('2027-09-09', '2026-12-01', 150),
      point('2027-09-10', '2026-12-01', 200),
      point('2027-09-11', '2026-12-01', 200),
      point('2027-09-01', '2026-12-02', 40),
      point('2027-09-02', '2026-12-02', 40),
      point('2027-09-03', '2026-12-02', 40),
      point('2027-09-04', '2026-12-02', 40),
    ]

    const colors = assignDepartureDateColors(series, dates)
    expect(colors).toEqual({
      '2027-09-01': 'blue',
      '2027-09-02': 'blue',
      '2027-09-03': 'blue',
      '2027-09-04': null,
      '2027-09-05': null,
      '2027-09-06': null,
      '2027-09-07': 'red',
      '2027-09-08': null,
      '2027-09-09': null,
      '2027-09-10': 'red',
      '2027-09-11': 'red',
    })
  })

  it('caps lowest-price dates at three and prefers the earliest departure dates', () => {
    const dates = ['2027-09-01', '2027-09-02', '2027-09-03', '2027-09-04']
    const series = dates.map((date) => point(date, '2026-12-01', 400))

    expect(assignDepartureDateColors(series, dates)).toEqual({
      '2027-09-01': 'blue',
      '2027-09-02': 'blue',
      '2027-09-03': 'blue',
      '2027-09-04': null,
    })
  })

  it('leaves dates with no series points uncolored', () => {
    const series = [point('2027-09-10', '2026-12-01', 700)]
    expect(assignDepartureDateColors(series, ['2027-09-10', '2027-09-17'])).toEqual({
      '2027-09-10': 'blue',
      '2027-09-17': null,
    })
  })
})

describe('chartLineColor', () => {
  it('paints criteria dates with rank colors and every other date light gray', () => {
    const dates = [
      '2027-09-01',
      '2027-09-02',
      '2027-09-03',
      '2027-09-04',
      '2027-09-05',
      '2027-09-06',
      '2027-09-07',
      '2027-09-08',
      '2027-09-09',
      '2027-09-10',
      '2027-09-11',
    ]
    const series = [
      point('2027-09-01', '2026-12-01', 80),
      point('2027-09-02', '2026-12-01', 80),
      point('2027-09-03', '2026-12-01', 90),
      point('2027-09-04', '2026-12-01', 90),
      point('2027-09-05', '2026-12-01', 90),
      point('2027-09-06', '2026-12-01', 90),
      point('2027-09-07', '2026-12-01', 150),
      point('2027-09-08', '2026-12-01', 150),
      point('2027-09-09', '2026-12-01', 150),
      point('2027-09-10', '2026-12-01', 200),
      point('2027-09-11', '2026-12-01', 200),
      point('2027-09-01', '2026-12-02', 40),
      point('2027-09-02', '2026-12-02', 40),
      point('2027-09-03', '2026-12-02', 40),
      point('2027-09-04', '2026-12-02', 40),
    ]

    const ranks = assignDepartureDateColors(series, dates)
    expect(chartLineColor('2027-09-01', ranks)).toBe(DEPARTURE_RANK_COLORS.blue)
    expect(chartLineColor('2027-09-02', ranks)).toBe(DEPARTURE_RANK_COLORS.blue)
    expect(chartLineColor('2027-09-03', ranks)).toBe(DEPARTURE_RANK_COLORS.blue)
    expect(chartLineColor('2027-09-04', ranks)).toBe(DEFAULT_CHART_LINE_COLOR)
    expect(chartLineColor('2027-09-05', ranks)).toBe(DEFAULT_CHART_LINE_COLOR)
    expect(chartLineColor('2027-09-06', ranks)).toBe(DEFAULT_CHART_LINE_COLOR)
    expect(chartLineColor('2027-09-07', ranks)).toBe(DEPARTURE_RANK_COLORS.red)
    expect(chartLineColor('2027-09-11', ranks)).toBe(DEPARTURE_RANK_COLORS.red)
    expect(DEFAULT_CHART_LINE_COLOR).toBe('#d0d0d0')

    const greenDates = [
      '2027-09-01',
      '2027-09-02',
      '2027-09-03',
      '2027-09-04',
      '2027-09-05',
      '2027-09-06',
      '2027-09-07',
    ]
    const greenAverages: Record<string, number> = {
      '2027-09-01': 30,
      '2027-09-02': 20,
      '2027-09-03': 40,
      '2027-09-04': 70,
      '2027-09-05': 60,
      '2027-09-06': 10,
      '2027-09-07': 50,
    }
    const greenSeries = greenDates.flatMap((date) => [
      point(date, '2026-12-01', greenAverages[date]!),
      point(date, '2026-12-02', greenAverages[date]!),
    ])
    greenSeries.push(point('2027-09-06', '2026-12-03', 5))
    const greenRanks = assignDepartureDateColors(greenSeries, greenDates)
    expect(chartLineColor('2027-09-01', greenRanks)).toBe(DEPARTURE_RANK_COLORS.green)
    expect(chartLineColor('2027-09-03', greenRanks)).toBe(DEFAULT_CHART_LINE_COLOR)
  })

  it('uses light gray when a selected date has no series points', () => {
    const series = [point('2027-09-10', '2026-12-01', 700)]
    const ranks = assignDepartureDateColors(series, ['2027-09-10', '2027-09-17'])
    expect(chartLineColor('2027-09-10', ranks)).toBe(DEPARTURE_RANK_COLORS.blue)
    expect(chartLineColor('2027-09-17', ranks)).toBe('#d0d0d0')
  })
})

describe('chartLineZIndex', () => {
  it('draws criteria lines in front of leftover gray lines', () => {
    const series = [
      point('2027-09-10', '2026-12-01', 700),
      point('2027-09-17', '2026-12-01', 900),
    ]
    const ranks = assignDepartureDateColors(series, ['2027-09-10', '2027-09-17'])

    expect(ranks['2027-09-10']).toBe('blue')
    expect(ranks['2027-09-17']).toBe('green')
    expect(chartLineZIndex('2027-09-10', ranks)).toBe(CRITERIA_CHART_LINE_Z_INDEX)
    expect(chartLineZIndex('2027-09-17', ranks)).toBe(CRITERIA_CHART_LINE_Z_INDEX)
    expect(CRITERIA_CHART_LINE_Z_INDEX).toBeGreaterThan(DEFAULT_CHART_LINE_Z_INDEX)
  })

  it('keeps leftover dates on the default chart layer', () => {
    const dates = ['2027-09-01', '2027-09-02', '2027-09-03', '2027-09-04']
    const series = dates.map((date) => point(date, '2026-12-01', 400))
    const ranks = assignDepartureDateColors(series, dates)

    expect(ranks['2027-09-04']).toBeNull()
    expect(chartLineZIndex('2027-09-01', ranks)).toBe(CRITERIA_CHART_LINE_Z_INDEX)
    expect(chartLineZIndex('2027-09-04', ranks)).toBe(DEFAULT_CHART_LINE_Z_INDEX)
  })

  it('keeps dots on criteria dates and hides leftover dots that would cover those lines', () => {
    const dates = ['2027-09-01', '2027-09-02', '2027-09-03', '2027-09-04']
    const series = dates.map((date) => point(date, '2026-12-01', 400))
    const ranks = assignDepartureDateColors(series, dates)

    expect(chartLineDot('2027-09-01', ranks)).toEqual({ r: 3 })
    expect(chartLineDot('2027-09-04', ranks)).toBe(false)
  })
})
