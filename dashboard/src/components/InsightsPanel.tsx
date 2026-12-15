import type { BestBuyMoment, CheapestDeparture } from '../api/types'

export type InsightsPanelProps = {
  cheapest: CheapestDeparture | null
  bestBuys: BestBuyMoment[]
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

export function InsightsPanel({ cheapest, bestBuys }: InsightsPanelProps) {
  return (
    <section className="panel insights" aria-label="Fare insights">
      <h2>Highlights</h2>
      <div className="insight-grid">
        <article data-testid="cheapest-departure">
          <h3>Cheapest departure</h3>
          {cheapest ? (
            <p>
              <strong>{cheapest.departure_date}</strong> at{' '}
              {formatMoney(cheapest.price, cheapest.currency)}
              <span className="muted">
                {' '}
                (as of {cheapest.as_of_calendar_day})
              </span>
            </p>
          ) : (
            <p className="muted">No cheapest departure for this selection.</p>
          )}
        </article>
        <article data-testid="best-buy-moments">
          <h3>Best buy moment</h3>
          {bestBuys.length === 0 ? (
            <p className="muted">No best-buy moments for this selection.</p>
          ) : (
            <ul>
              {bestBuys.map((moment) => (
                <li key={`${moment.departure_date}-${moment.calendar_day}`}>
                  <strong>{moment.departure_date}</strong>: lowest{' '}
                  {formatMoney(moment.min_price, moment.currency)} on{' '}
                  {moment.calendar_day}
                </li>
              ))}
            </ul>
          )}
        </article>
      </div>
    </section>
  )
}
