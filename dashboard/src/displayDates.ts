const ISO_DATE = /^(\d{4})-(\d{2})-(\d{2})$/
const ISO_TIMESTAMP =
  /\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?(?:Z|[+-]\d{2}:\d{2})/g
const ISO_DATE_IN_TEXT = /\d{4}-\d{2}-\d{2}/g
const DISPLAY_ZONE = 'America/Sao_Paulo'

export function formatDisplayDate(value: string): string {
  const match = ISO_DATE.exec(value)
  if (!match) {
    return value
  }
  return `${match[3]}/${match[2]}/${match[1]}`
}

export function formatDisplayTimestamp(value: string): string {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return value
  }
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: DISPLAY_ZONE,
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(date)
  const part = (type: Intl.DateTimeFormatPartTypes) =>
    parts.find((item) => item.type === type)?.value ?? ''
  return `${part('day')}/${part('month')}/${part('year')} ${part('hour')}:${part('minute')}`
}

export function formatDatesInText(text: string): string {
  return text
    .replace(ISO_TIMESTAMP, (value) => formatDisplayTimestamp(value))
    .replace(ISO_DATE_IN_TEXT, (value) => formatDisplayDate(value))
}

export function formatRouteWindow(route: {
  origin: string
  destination: string
  from_date: string
  to_date: string
}): string {
  return `${route.origin} → ${route.destination} (${formatDisplayDate(route.from_date)} → ${formatDisplayDate(route.to_date)})`
}
