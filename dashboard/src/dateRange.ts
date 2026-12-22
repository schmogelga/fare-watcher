const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/

export type DateRange = {
  start: string
  end: string
}

export function isIsoDate(value: string): boolean {
  return ISO_DATE.test(value.trim())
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
