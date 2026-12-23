import { useState } from 'react'
import {
  assignDepartureDateColors,
  DEPARTURE_RANK_COLORS,
  type DepartureDateRank,
} from '../api/departureDateColors'
import type { SeriesPoint } from '../api/types'
import {
  formatMonthLabel,
  monthGrid,
  monthsCoveringDates,
  WEEKDAY_LABELS,
  yearMonthKey,
} from '../calendarGrid'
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
  const months = monthsCoveringDates(departureDates)
  const loadedDates = new Set(departureDates)
  const datesKey = departureDates.join(',')
  const [page, setPage] = useState({ datesKey, index: 0 })
  const monthIndex = page.datesKey === datesKey ? page.index : 0
  const currentMonth = months[Math.min(monthIndex, Math.max(months.length - 1, 0))]
  const canGoPrevious = monthIndex > 0
  const canGoNext = monthIndex < months.length - 1

  function goToMonth(index: number) {
    setPage({ datesKey, index })
  }

  return (
    <section className="panel departure-date-colors" aria-label="Departure date colors">
      <h2>Departure dates</h2>
      <p className="hint">
        Colors come from the loaded history. The calendar paints each day with those
        colors. Blue marks dates that contain the lowest observed price, green marks
        the lowest averages, and red marks the highest averages. A date that qualifies
        for more than one color is blue first, then green, then red. Ties use the
        earliest departure date. Previous and Next move between months.
      </p>
      <div className="departure-calendar" data-testid="departure-date-colors">
        {currentMonth ? (
          <>
            <div className="departure-calendar-nav">
              <button
                type="button"
                className="departure-calendar-nav-button"
                data-testid="departure-calendar-prev"
                onClick={() => goToMonth(Math.max(0, monthIndex - 1))}
                disabled={!canGoPrevious}
              >
                Previous
              </button>
              <p className="departure-calendar-month" data-testid="departure-calendar-month">
                {formatMonthLabel(currentMonth)}
              </p>
              <button
                type="button"
                className="departure-calendar-nav-button"
                data-testid="departure-calendar-next"
                onClick={() => goToMonth(Math.min(months.length - 1, monthIndex + 1))}
                disabled={!canGoNext}
              >
                Next
              </button>
            </div>
            <div
              className="departure-calendar-grid"
              role="grid"
              aria-label={`${formatMonthLabel(currentMonth)} departure dates`}
              data-month={yearMonthKey(currentMonth)}
            >
              <div className="departure-calendar-weekdays" role="row">
                {WEEKDAY_LABELS.map((label) => (
                  <span key={label} className="departure-calendar-weekday" role="columnheader">
                    {label}
                  </span>
                ))}
              </div>
              {monthGrid(currentMonth).map((week, weekIndex) => (
                <div key={`${yearMonthKey(currentMonth)}-${weekIndex}`} className="departure-calendar-week" role="row">
                  {week.map((iso, dayIndex) => {
                    if (!iso) {
                      return (
                        <span
                          key={`pad-${weekIndex}-${dayIndex}`}
                          className="departure-calendar-day is-pad"
                          role="gridcell"
                        />
                      )
                    }
                    const dayNumber = Number(iso.slice(-2))
                    if (!loadedDates.has(iso)) {
                      return (
                        <span
                          key={iso}
                          className="departure-calendar-day is-unloaded"
                          role="gridcell"
                          data-testid={`calendar-day-${iso}`}
                          title={formatDisplayDate(iso)}
                        >
                          <span aria-hidden="true">{dayNumber}</span>
                          <span className="visually-hidden">{formatDisplayDate(iso)}</span>
                        </span>
                      )
                    }
                    const rank = ranks[iso]
                    const displayDate = formatDisplayDate(iso)
                    return (
                      <span
                        key={iso}
                        role="gridcell"
                        data-testid={`departure-date-${iso}`}
                        data-rank={rank ?? 'none'}
                        className={
                          rank
                            ? `departure-calendar-day departure-date rank-${rank}`
                            : 'departure-calendar-day departure-date'
                        }
                        style={rank ? { color: DEPARTURE_RANK_COLORS[rank] } : undefined}
                        title={rank ? `${displayDate} ${RANK_LABEL[rank]}` : displayDate}
                      >
                        <span aria-hidden="true">{dayNumber}</span>
                        <span className="visually-hidden">
                          {displayDate}
                          {rank ? ` ${RANK_LABEL[rank]}` : ''}
                        </span>
                      </span>
                    )
                  })}
                </div>
              ))}
            </div>
          </>
        ) : null}
      </div>
    </section>
  )
}
