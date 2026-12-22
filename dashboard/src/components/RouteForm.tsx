import type { Airport } from '../api/types'
import { AirportSelect } from './AirportSelect'

export type RouteFormProps = {
  origin: string
  destination: string
  airports: Airport[]
  onOriginChange: (value: string) => void
  onDestinationChange: (value: string) => void
  disabled?: boolean
  idPrefix: string
}

export function RouteForm({
  origin,
  destination,
  airports,
  onOriginChange,
  onDestinationChange,
  disabled = false,
  idPrefix,
}: RouteFormProps) {
  return (
    <fieldset className="panel route-form" disabled={disabled}>
      <legend>Route</legend>
      <AirportSelect
        label="Origin"
        ariaLabel={`${idPrefix} origin airport`}
        value={origin}
        airports={airports}
        onChange={onOriginChange}
        disabled={disabled}
        placeholder="POA or Porto Alegre"
      />
      <AirportSelect
        label="Destination"
        ariaLabel={`${idPrefix} destination airport`}
        value={destination}
        airports={airports}
        onChange={onDestinationChange}
        disabled={disabled}
        placeholder="LIS or Lisbon"
      />
    </fieldset>
  )
}
