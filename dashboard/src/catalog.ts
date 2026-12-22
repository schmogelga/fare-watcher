import type { Airport } from './api/types'

export function isKnownAirport(airports: Airport[], iata: string): boolean {
  const code = iata.trim().toUpperCase()
  return airports.some((airport) => airport.iata === code)
}

export function isKnownRoute(airports: Airport[], origin: string, destination: string): boolean {
  return isKnownAirport(airports, origin) && isKnownAirport(airports, destination)
}
