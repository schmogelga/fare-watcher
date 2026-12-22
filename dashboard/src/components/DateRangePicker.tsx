import { isInvertedRange, type DateRange } from '../dateRange'

export type DateRangePickerProps = {
  idPrefix: string
  range: DateRange
  onChange: (range: DateRange) => void
  disabled?: boolean
}

export function DateRangePicker({
  idPrefix,
  range,
  onChange,
  disabled = false,
}: DateRangePickerProps) {
  const inverted = isInvertedRange(range)

  return (
    <fieldset className="panel departure-picker" disabled={disabled}>
      <legend>Departure window</legend>
      <p className="hint">
        Inclusive one-way departure dates, from the first day through the last day.
      </p>
      <div className="date-range-row">
        <label className="field">
          <span>Start</span>
          <input
            type="date"
            value={range.start}
            aria-label={`${idPrefix} departure window start`}
            onChange={(event) => onChange({ ...range, start: event.target.value })}
          />
        </label>
        <label className="field">
          <span>End</span>
          <input
            type="date"
            value={range.end}
            aria-label={`${idPrefix} departure window end`}
            onChange={(event) => onChange({ ...range, end: event.target.value })}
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
