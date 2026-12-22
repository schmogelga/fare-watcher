import type { SeriesPoint } from './types'

/** One row per calendar day with a price column per departure date. */
export type ChartRow = {
  calendar_day: string
  [departureDate: string]: string | number | null
}

/**
 * Pivot API series points into Recharts-friendly rows
 * (x = calendar_day, one key per departure_date).
 */
export function seriesToChartRows(
  series: SeriesPoint[],
  departureDates: string[],
): ChartRow[] {
  const byDay = new Map<string, ChartRow>()

  for (const point of series) {
    let row = byDay.get(point.calendar_day)
    if (!row) {
      row = { calendar_day: point.calendar_day }
      for (const date of departureDates) {
        row[date] = null
      }
      byDay.set(point.calendar_day, row)
    }
    row[point.departure_date] = point.min_price
  }

  return [...byDay.values()].sort((a, b) =>
    a.calendar_day.localeCompare(b.calendar_day),
  )
}
