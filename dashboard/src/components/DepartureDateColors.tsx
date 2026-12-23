import {
  assignDepartureDateColors,
  DEPARTURE_RANK_COLORS,
  type DepartureDateRank,
} from '../api/departureDateColors'
import type { SeriesPoint } from '../api/types'
import { formatDisplayDate } from '../displayDates'

export type DepartureDateColorsProps = {
  series: SeriesPoint[]
  departureDates: string[]
}

const RANK_LABEL: Record<DepartureDateRank, string> = {
  blue: 'lowest observed price',
  green: 'lowest average',
  red: 'highest average',
}

export function DepartureDateColors({ series, departureDates }: DepartureDateColorsProps) {
  const ranks = assignDepartureDateColors(series, departureDates)

  return (
    <section className="panel departure-date-colors" aria-label="Departure date colors">
      <h2>Departure dates</h2>
      <p className="hint">
        Colors come from the loaded history. Blue marks dates that contain the lowest
        observed price, green marks the lowest averages, and red marks the highest
        averages. A date that qualifies for more than one color is blue first, then
        green, then red. Ties use the earliest departure date.
      </p>
      <ul className="departure-date-list" data-testid="departure-date-colors">
        {departureDates.map((date) => {
          const rank = ranks[date]
          return (
            <li
              key={date}
              data-testid={`departure-date-${date}`}
              data-rank={rank ?? 'none'}
              className={rank ? `departure-date rank-${rank}` : 'departure-date'}
              style={rank ? { color: DEPARTURE_RANK_COLORS[rank] } : undefined}
            >
              <span className="departure-date-label">{formatDisplayDate(date)}</span>
              {rank ? <span className="muted"> {RANK_LABEL[rank]}</span> : null}
            </li>
          )
        })}
      </ul>
    </section>
  )
}
