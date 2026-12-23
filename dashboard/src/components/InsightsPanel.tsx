import type { CheapestDeparture } from '../api/types'
import { formatDisplayDate } from '../displayDates'

export type InsightsPanelProps = {
  cheapest: CheapestDeparture | null
}

function formatMoney(amount: number, currency: string): string {
  try {
    return new Intl.NumberFormat(undefined, {
      style: 'currency',
      currency,
      maximumFractionDigits: 2,
    }).format(amount)
  } catch {
    return `${amount} ${currency}`
  }
}

export function InsightsPanel({ cheapest }: InsightsPanelProps) {
  return (
    <section className="panel insights" aria-label="Fare insights">
      <h2>Highlights</h2>
      <article data-testid="cheapest-departure">
        <h3>Cheapest departure</h3>
        {cheapest ? (
          <p>
            <strong>{formatDisplayDate(cheapest.departure_date)}</strong> at{' '}
            {formatMoney(cheapest.price, cheapest.currency)}
            <span className="muted">
              {' '}
              (as of {formatDisplayDate(cheapest.as_of_calendar_day)})
            </span>
          </p>
        ) : (
          <p className="muted">No cheapest departure for this selection.</p>
        )}
      </article>
    </section>
  )
}
