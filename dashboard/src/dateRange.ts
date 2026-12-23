const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/
const DISPLAY_DATE = /^(\d{2})\/(\d{2})\/(\d{4})$/

export type DateRange = {
  start: string
  end: string
}

export function isIsoDate(value: string): boolean {
  return ISO_DATE.test(value.trim()) && isRealCalendarDate(value.trim())
}

export function parseDisplayDate(value: string): string | null {
  const trimmed = value.trim()
  if (isIsoDate(trimmed)) {
    return trimmed
  }
  const match = DISPLAY_DATE.exec(trimmed)
  if (!match) {
    return null
  }
  const iso = `${match[3]}-${match[2]}-${match[1]}`
  return isRealCalendarDate(iso) ? iso : null
}

function isRealCalendarDate(iso: string): boolean {
  const [year, month, day] = iso.split('-').map(Number)
  const date = new Date(Date.UTC(year, month - 1, day))
  return (
    date.getUTCFullYear() === year &&
    date.getUTCMonth() === month - 1 &&
    date.getUTCDate() === day
  )
}

export function isCompleteRange(range: DateRange): boolean {
  return isIsoDate(range.start) && isIsoDate(range.end)
}

export function isInvertedRange(range: DateRange): boolean {
  return isCompleteRange(range) && range.start.trim() > range.end.trim()
}

export function isValidInclusiveRange(range: DateRange): boolean {
  return isCompleteRange(range) && !isInvertedRange(range)
}

export function datesInInclusiveRange(dates: string[], range: DateRange): string[] {
  if (!isValidInclusiveRange(range)) {
    return []
  }
  const start = range.start.trim()
  const end = range.end.trim()
  return dates.filter((date) => date >= start && date <= end)
}
