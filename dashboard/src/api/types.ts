/** Types aligned with docs/openapi-v0.yaml FareHistoryResponse. */

export type SeriesPoint = {
  departure_date: string
  calendar_day: string
  min_price: number
  currency: string
}

export type CheapestDeparture = {
  departure_date: string
  price: number
  currency: string
  as_of_calendar_day: string
}

export type BestBuyMoment = {
  departure_date: string
  calendar_day: string
  min_price: number
  currency: string
}

export type FareHistoryResponse = {
  origin: string
  destination: string
  departure_dates: string[]
  series: SeriesPoint[]
  cheapest_departure: CheapestDeparture | null
  best_buy_moments: BestBuyMoment[]
}

export type FareDeparturesResponse = {
  origin: string
  destination: string
  departure_dates: string[]
}

export type CollectRequest = {
  origin: string
  destination: string
  from_date: string
  to_date: string
}

export type CollectImportedResponse = {
  status: 'imported'
  origin: string
  destination: string
  from_date: string
  to_date: string
  inserted_rows: number
  snapshot: string
}

export type IncomingImportResponse = {
  status: 'imported'
  imported_files: number
  inserted_rows: number
  quarantined_files: number
}

export type Airport = {
  iata: string
  city: string
}

export type AirportsResponse = {
  airports: Airport[]
}

export type FareCollection = {
  origin: string
  destination: string
  collected_at: string
  source: string
  trip_type: string
  price_count: number
  departure_dates: string[]
}

export type FareCollectionsResponse = {
  collections: FareCollection[]
}

export type FareCollectionRow = {
  departure_date: string
  price: number
  currency: string
}

export type FareCollectionRowsResponse = {
  source: string
  origin: string
  destination: string
  trip_type: string
  collected_at: string
  rows: FareCollectionRow[]
}

export type FareDeleteResponse = {
  deleted_rows: number
}

export type CollectTimesResponse = {
  tracked_route_id: number
  timezone: string
  times: string[]
}

export type TrackedRoute = {
  id: number
  origin: string
  destination: string
  from_date: string
  to_date: string
  created_at: string
}

export type TrackedRoutesResponse = {
  tracked_routes: TrackedRoute[]
}

export type TrackedRouteRequest = {
  origin: string
  destination: string
  from_date: string
  to_date: string
}

export type TrackedRouteDeleteResponse = {
  id: number
  deleted_rows: number
}

export type CollectRun = {
  id: number
  origin: string
  destination: string
  from_date: string
  to_date: string
  trigger: 'manual' | 'scheduled' | string
  status: 'imported' | 'quarantined' | 'failed' | string
  started_at: string
  finished_at: string
  collected_at: string | null
  error: string | null
  scraper_log: string
}

export type CollectRunsResponse = {
  tracked_route_id: number | null
  runs: CollectRun[]
}

export type ApiErrorBody = {
  error: string
}

export class FareApiError extends Error {
  readonly status: number
  readonly body: string

  constructor(status: number, body: string) {
    super(body || `API request failed with status ${status}`)
    this.name = 'FareApiError'
    this.status = status
    this.body = body
  }
}
