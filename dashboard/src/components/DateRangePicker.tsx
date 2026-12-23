import { useEffect, useState } from 'react'
import { isInvertedRange, parseDisplayDate, type DateRange } from '../dateRange'
import { formatDisplayDate } from '../displayDates'

export type DateRangePickerProps = {
  idPrefix: string
  range: DateRange
  onChange: (range: DateRange) => void
  disabled?: boolean
}

function displayValue(isoOrText: string): string {
  const parsed = parseDisplayDate(isoOrText)
  return parsed ? formatDisplayDate(parsed) : isoOrText
}

export function DateRangePicker({
  idPrefix,
  range,
  onChange,
  disabled = false,
}: DateRangePickerProps) {
  const inverted = isInvertedRange(range)
  const [startText, setStartText] = useState(() => displayValue(range.start))
  const [endText, setEndText] = useState(() => displayValue(range.end))

  useEffect(() => {
    setStartText(displayValue(range.start))
  }, [range.start])

  useEffect(() => {
    setEndText(displayValue(range.end))
  }, [range.end])

  function commit(nextStart: string, nextEnd: string) {
    onChange({
      start: parseDisplayDate(nextStart) ?? nextStart,
      end: parseDisplayDate(nextEnd) ?? nextEnd,
    })
  }

  return (
    <fieldset className="panel departure-picker" disabled={disabled}>
      <legend>Departure window</legend>
      <p className="hint">
        Inclusive one-way departure dates, from the first day through the last day. Use dd/mm/aaaa.
      </p>
      <div className="date-range-row">
        <label className="field">
          <span>Start</span>
          <input
            type="text"
            inputMode="numeric"
            placeholder="dd/mm/aaaa"
            value={startText}
            aria-label={`${idPrefix} departure window start`}
            onChange={(event) => {
              const next = event.target.value
              setStartText(next)
              commit(next, endText)
            }}
          />
        </label>
        <label className="field">
          <span>End</span>
          <input
            type="text"
            inputMode="numeric"
            placeholder="dd/mm/aaaa"
            value={endText}
            aria-label={`${idPrefix} departure window end`}
            onChange={(event) => {
              const next = event.target.value
              setEndText(next)
              commit(startText, next)
            }}
          />
        </label>
      </div>
      {inverted ? (
        <p className="hint" data-testid={`${idPrefix.toLowerCase()}-range-error`} role="alert">
          Start date must be on or before the end date.
        </p>
      ) : null}
    </fieldset>
  )
}
