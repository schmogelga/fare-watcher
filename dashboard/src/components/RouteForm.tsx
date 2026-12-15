export type RouteFormProps = {
  origin: string
  destination: string
  onOriginChange: (value: string) => void
  onDestinationChange: (value: string) => void
  disabled?: boolean
}

export function RouteForm({
  origin,
  destination,
  onOriginChange,
  onDestinationChange,
  disabled = false,
}: RouteFormProps) {
  return (
    <fieldset className="panel route-form" disabled={disabled}>
      <legend>Route</legend>
      <label className="field">
        <span>Origin</span>
        <input
          name="origin"
          type="text"
          autoComplete="off"
          spellCheck={false}
          maxLength={8}
          placeholder="POA"
          value={origin}
          onChange={(event) => onOriginChange(event.target.value)}
          aria-label="Origin airport code"
        />
      </label>
      <label className="field">
        <span>Destination</span>
        <input
          name="destination"
          type="text"
          autoComplete="off"
          spellCheck={false}
          maxLength={8}
          placeholder="LIS"
          value={destination}
          onChange={(event) => onDestinationChange(event.target.value)}
          aria-label="Destination airport code"
        />
      </label>
    </fieldset>
  )
}
