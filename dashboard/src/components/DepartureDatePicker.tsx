import { useState } from 'react'

export type DepartureDatePickerProps = {
  dates: string[]
  onChange: (dates: string[]) => void
  disabled?: boolean
}

export function DepartureDatePicker({
  dates,
  onChange,
  disabled = false,
}: DepartureDatePickerProps) {
  const [draft, setDraft] = useState('')

  function addDate() {
    const value = draft.trim()
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) {
      return
    }
    if (dates.includes(value)) {
      setDraft('')
      return
    }
    onChange([...dates, value].sort())
    setDraft('')
  }

  function removeDate(date: string) {
    onChange(dates.filter((item) => item !== date))
  }

  return (
    <fieldset className="panel departure-picker" disabled={disabled}>
      <legend>Departure dates</legend>
      <p className="hint">Select at least two departure dates to compare.</p>
      <div className="date-add-row">
        <label className="field grow">
          <span>Add date</span>
          <input
            name="departure_date_draft"
            type="date"
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
            aria-label="Departure date to add"
          />
        </label>
        <button type="button" className="secondary" onClick={addDate} disabled={!draft}>
          Add
        </button>
      </div>
      {dates.length === 0 ? (
        <p className="muted" data-testid="no-dates-yet">
          No departure dates selected yet.
        </p>
      ) : (
        <ul className="date-list" aria-label="Selected departure dates">
          {dates.map((date) => (
            <li key={date}>
              <span>{date}</span>
              <button
                type="button"
                className="linkish"
                onClick={() => removeDate(date)}
                aria-label={`Remove ${date}`}
              >
                Remove
              </button>
            </li>
          ))}
        </ul>
      )}
    </fieldset>
  )
}
