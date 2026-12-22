import type { SeriesPoint } from './types'

/** Rank colors applied to Results departure dates after history loads. */
export type DepartureDateRank = 'blue' | 'green' | 'red'

export const LOWEST_AVERAGE_COUNT = 3
export const HIGHEST_AVERAGE_COUNT = 3
export const LOWEST_PRICE_DATE_COUNT = 3

export const DEPARTURE_RANK_COLORS: Record<DepartureDateRank, string> = {
  blue: '#1d4ed8',
  green: '#15803d',
  red: '#be123c',
}

/** Chart series color for departure dates that are not in a criteria group. */
export const DEFAULT_CHART_LINE_COLOR = '#d0d0d0'

/** Recharts Line layer for leftover dates. Matches the library default. */
export const DEFAULT_CHART_LINE_Z_INDEX = 400

/**
 * Recharts Line layer for blue, green, and red criteria dates.
 * Kept above leftover strokes (400) and below the default Line dot layer (600).
 */
export const CRITERIA_CHART_LINE_Z_INDEX = 410

export type DepartureDateStats = {
  departure_date: string
  average: number
  minPrice: number
}

type RankedDate = {
  departure_date: string
  value: number
}

function compareDate(a: string, b: string): number {
  return a.localeCompare(b)
}

/**
 * Average of loaded min prices for one departure date.
 * Dates with no series points are omitted.
 */
export function departureDateStats(
  series: SeriesPoint[],
  departureDates: string[],
): DepartureDateStats[] {
  const totals = new Map<string, { sum: number; count: number; minPrice: number }>()

  for (const point of series) {
    const current = totals.get(point.departure_date)
    if (!current) {
      totals.set(point.departure_date, {
        sum: point.min_price,
        count: 1,
        minPrice: point.min_price,
      })
      continue
    }
    current.sum += point.min_price
    current.count += 1
    if (point.min_price < current.minPrice) {
      current.minPrice = point.min_price
    }
  }

  const wanted = new Set(departureDates)
  return [...totals.entries()]
    .filter(([date]) => wanted.has(date))
    .map(([departure_date, stats]) => ({
      departure_date,
      average: stats.sum / stats.count,
      minPrice: stats.minPrice,
    }))
    .sort((a, b) => compareDate(a.departure_date, b.departure_date))
}

function takeRanked(rows: RankedDate[], count: number, direction: 'asc' | 'desc'): string[] {
  const sorted = [...rows].sort((a, b) => {
    const valueOrder = direction === 'asc' ? a.value - b.value : b.value - a.value
    if (valueOrder !== 0) {
      return valueOrder
    }
    return compareDate(a.departure_date, b.departure_date)
  })
  return sorted.slice(0, Math.min(count, sorted.length)).map((row) => row.departure_date)
}

/**
 * Color map for loaded departure dates.
 *
 * Independent sets, then one color per date:
 * 1. Blue — up to 3 dates that contain the single lowest price in the loaded series.
 * 2. Green — up to 3 dates with the lowest average prices.
 * 3. Red — up to 3 dates with the highest average prices.
 *
 * Overlap priority: blue, then green, then red.
 * Ties in every ranking break on lexicographically earliest departure_date.
 * If fewer dates qualify than a color count, only those dates are colored.
 */
export function assignDepartureDateColors(
  series: SeriesPoint[],
  departureDates: string[],
): Record<string, DepartureDateRank | null> {
  const colors: Record<string, DepartureDateRank | null> = {}
  for (const date of departureDates) {
    colors[date] = null
  }

  const stats = departureDateStats(series, departureDates)
  if (stats.length === 0) {
    return colors
  }

  const globalMin = Math.min(...stats.map((row) => row.minPrice))
  const lowestPriceDates = takeRanked(
    stats
      .filter((row) => row.minPrice === globalMin)
      .map((row) => ({ departure_date: row.departure_date, value: row.minPrice })),
    LOWEST_PRICE_DATE_COUNT,
    'asc',
  )
  const lowestAverageDates = takeRanked(
    stats.map((row) => ({ departure_date: row.departure_date, value: row.average })),
    LOWEST_AVERAGE_COUNT,
    'asc',
  )
  const highestAverageDates = takeRanked(
    stats.map((row) => ({ departure_date: row.departure_date, value: row.average })),
    HIGHEST_AVERAGE_COUNT,
    'desc',
  )

  const blue = new Set(lowestPriceDates)
  const green = new Set(lowestAverageDates)
  const red = new Set(highestAverageDates)

  for (const date of departureDates) {
    if (blue.has(date)) {
      colors[date] = 'blue'
    } else if (green.has(date)) {
      colors[date] = 'green'
    } else if (red.has(date)) {
      colors[date] = 'red'
    }
  }

  return colors
}

export function colorForRankedDeparture(
  date: string,
  ranks: Record<string, DepartureDateRank | null>,
  fallback: string,
): string {
  const rank = ranks[date]
  return rank ? DEPARTURE_RANK_COLORS[rank] : fallback
}

/** Chart stroke for one departure: criteria rank color, otherwise light gray. */
export function chartLineColor(
  date: string,
  ranks: Record<string, DepartureDateRank | null>,
): string {
  return colorForRankedDeparture(date, ranks, DEFAULT_CHART_LINE_COLOR)
}

/** Draw criteria lines in front of leftover gray lines. */
export function chartLineZIndex(
  date: string,
  ranks: Record<string, DepartureDateRank | null>,
): number {
  return ranks[date] ? CRITERIA_CHART_LINE_Z_INDEX : DEFAULT_CHART_LINE_Z_INDEX
}

/**
 * Leftover Line dots use Recharts' scatter layer (600), which sits above every
 * Line stroke. Hide those leftover dots so they cannot cover criteria lines.
 */
export function chartLineDot(
  date: string,
  ranks: Record<string, DepartureDateRank | null>,
): { r: number } | false {
  return ranks[date] ? { r: 3 } : false
}
