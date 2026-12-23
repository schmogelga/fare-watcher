export type YearMonth = {
  year: number
  month: number
}

export const WEEKDAY_LABELS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'] as const

const MONTH_NAMES = [
  'January',
  'February',
  'March',
  'April',
  'May',
  'June',
  'July',
  'August',
  'September',
  'October',
  'November',
  'December',
] as const

export function parseIsoYearMonth(iso: string): YearMonth | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso.trim())
  if (!match) {
    return null
  }
  const year = Number(match[1])
  const month = Number(match[2])
  if (month < 1 || month > 12) {
    return null
  }
  return { year, month }
}

export function compareYearMonth(a: YearMonth, b: YearMonth): number {
  if (a.year !== b.year) {
    return a.year - b.year
  }
  return a.month - b.month
}

export function addCalendarMonths(value: YearMonth, delta: number): YearMonth {
  const index = value.year * 12 + (value.month - 1) + delta
  const year = Math.floor(index / 12)
  const month = (index % 12) + 1
  return { year, month }
}

export function yearMonthKey(value: YearMonth): string {
  return `${value.year}-${String(value.month).padStart(2, '0')}`
}

export function formatMonthLabel(value: YearMonth): string {
  return `${MONTH_NAMES[value.month - 1]} ${value.year}`
}

export function isoDate(year: number, month: number, day: number): string {
  return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
}

/** Consecutive months from the earliest loaded departure date through the latest. */
export function monthsCoveringDates(dates: string[]): YearMonth[] {
  const months = dates
    .map(parseIsoYearMonth)
    .filter((value): value is YearMonth => value !== null)
    .sort(compareYearMonth)
  if (months.length === 0) {
    return []
  }
  const start = months[0]!
  const end = months[months.length - 1]!
  const covered: YearMonth[] = []
  let current = start
  while (compareYearMonth(current, end) <= 0) {
    covered.push(current)
    current = addCalendarMonths(current, 1)
  }
  return covered
}

function daysInMonth(year: number, month: number): number {
  return new Date(Date.UTC(year, month, 0)).getUTCDate()
}

/** Monday-first weeks. Padding cells outside the month are null. */
export function monthGrid(value: YearMonth): Array<Array<string | null>> {
  const firstWeekday = new Date(Date.UTC(value.year, value.month - 1, 1)).getUTCDay()
  const leading = (firstWeekday + 6) % 7
  const dayCount = daysInMonth(value.year, value.month)
  const cells: Array<string | null> = []
  for (let i = 0; i < leading; i += 1) {
    cells.push(null)
  }
  for (let day = 1; day <= dayCount; day += 1) {
    cells.push(isoDate(value.year, value.month, day))
  }
  while (cells.length % 7 !== 0) {
    cells.push(null)
  }
  const weeks: Array<Array<string | null>> = []
  for (let i = 0; i < cells.length; i += 7) {
    weeks.push(cells.slice(i, i + 7))
  }
  return weeks
}
