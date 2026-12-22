import { useId, useMemo, useState } from 'react'
import { airportLabel, filterAirports } from '../api/airports'
import type { Airport } from '../api/types'

export type AirportSelectProps = {
  label: string
  ariaLabel: string
  value: string
  airports: Airport[]
  onChange: (iata: string) => void
  disabled?: boolean
  placeholder?: string
}

export function AirportSelect({
  label,
  ariaLabel,
  value,
  airports,
  onChange,
  disabled = false,
  placeholder = 'Type IATA or city',
}: AirportSelectProps) {
  const listId = useId()
  const selected = airports.find((airport) => airport.iata === value)
  const committedLabel = selected ? airportLabel(selected) : value
  const [draft, setDraft] = useState<string | null>(null)
  const [open, setOpen] = useState(false)
  const display = draft ?? committedLabel
  const matches = useMemo(
    () => filterAirports(airports, draft ?? ''),
    [airports, draft],
  )

  function choose(airport: Airport) {
    onChange(airport.iata)
    setDraft(null)
    setOpen(false)
  }

  return (
    <label className="field airport-select">
      <span>{label}</span>
      <input
        type="text"
        autoComplete="off"
        spellCheck={false}
        role="combobox"
        aria-label={ariaLabel}
        aria-expanded={open}
        aria-controls={listId}
        aria-autocomplete="list"
        placeholder={placeholder}
        value={display}
        disabled={disabled}
        onFocus={() => setOpen(true)}
        onChange={(event) => {
          setDraft(event.target.value)
          setOpen(true)
        }}
        onBlur={() => {
          window.setTimeout(() => {
            setOpen(false)
            setDraft(null)
          }, 120)
        }}
      />
      {open ? (
        <ul id={listId} className="airport-options" role="listbox" aria-label={`${label} matches`}>
          {matches.length === 0 ? (
            <li className="airport-empty">No matching airports</li>
          ) : (
            matches.map((airport) => (
              <li key={airport.iata}>
                <button
                  type="button"
                  role="option"
                  aria-selected={airport.iata === value}
                  onMouseDown={(event) => event.preventDefault()}
                  onClick={() => choose(airport)}
                >
                  {airportLabel(airport)}
                </button>
              </li>
            ))
          )}
        </ul>
      ) : null}
    </label>
  )
}
