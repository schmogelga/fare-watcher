import type {
  AirportsResponse,
  CollectImportedResponse,
  IncomingImportResponse,
  FareCollectionRowsResponse,
  FareCollectionsResponse,
  FareDeparturesResponse,
  FareHistoryResponse,
} from '../src/api/types'

export const sampleCollect: CollectImportedResponse = {
  status: 'imported',
  origin: 'POA',
  destination: 'LIS',
  from_date: '2027-09-10',
  to_date: '2027-09-17',
  inserted_rows: 2,
  snapshot: 'processed/playwright-generic_POA-LIS.json',
}

export const sampleIncomingImport: IncomingImportResponse = {
  status: 'imported',
  imported_files: 2,
  inserted_rows: 5,
  quarantined_files: 1,
}

export const emptyIncomingImport: IncomingImportResponse = {
  status: 'imported',
  imported_files: 0,
  inserted_rows: 0,
  quarantined_files: 0,
}

export const defaultCollectTimes = {
  tracked_route_id: 1,
  timezone: 'America/Sao_Paulo',
  times: ['10:00', '16:00'],
}

export const sampleTrackedRoute = {
  id: 1,
  origin: 'POA',
  destination: 'LIS',
  from_date: '2027-09-10',
  to_date: '2027-09-17',
  created_at: '2026-12-22T13:00:00Z',
}

export const emptyTrackedRoutes = {
  tracked_routes: [],
}

export const sampleTrackedRoutes = {
  tracked_routes: [sampleTrackedRoute],
}

export const sampleCollectRuns = {
  tracked_route_id: 1,
  runs: [
    {
      id: 2,
      origin: 'POA',
      destination: 'LIS',
      from_date: '2027-09-10',
      to_date: '2027-09-17',
      trigger: 'scheduled',
      status: 'failed',
      started_at: '2026-12-22T19:00:00Z',
      finished_at: '2026-12-22T19:00:08Z',
      collected_at: null,
      error: 'Scraper process failed (exit 1): Scrape failed: Date calendar prices did not load',
      scraper_log:
        'POA-LIS 2027-09-10 2027-09-17 opened the page\nPOA-LIS 2027-09-10 2027-09-17 last completed step: prices did not appear\nPOA-LIS 2027-09-10 2027-09-17 error: Date calendar prices did not load',
    },
    {
      id: 1,
      origin: 'POA',
      destination: 'LIS',
      from_date: '2027-09-10',
      to_date: '2027-09-17',
      trigger: 'manual',
      status: 'imported',
      started_at: '2026-12-22T13:00:00Z',
      finished_at: '2026-12-22T13:00:04Z',
      collected_at: '2026-12-15T14:30:00Z',
      error: null,
      scraper_log: 'POA-LIS 2027-09-10 2027-09-17 opened the page\nPOA-LIS 2027-09-10 2027-09-17 kept 1 day',
    },
  ],
}

export const emptyCollectRuns = {
  tracked_route_id: 1,
  runs: [],
}

export const sampleDepartures: FareDeparturesResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: ['2027-09-10', '2027-09-17', '2027-10-01'],
}

export const sampleAirports: AirportsResponse = {
  airports: [
    { iata: 'POA', city: 'Porto Alegre' },
    { iata: 'GRU', city: 'Sao Paulo' },
    { iata: 'LIS', city: 'Lisbon' },
    { iata: 'OPO', city: 'Porto' },
    { iata: 'FLN', city: 'Florianopolis' },
  ],
}

export const sampleHistory: FareHistoryResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: ['2027-09-10', '2027-09-17'],
  series: [
    {
      departure_date: '2027-09-10',
      calendar_day: '2026-12-01',
      min_price: 920,
      currency: 'BRL',
    },
    {
      departure_date: '2027-09-10',
      calendar_day: '2026-12-02',
      min_price: 880,
      currency: 'BRL',
    },
    {
      departure_date: '2027-09-17',
      calendar_day: '2026-12-01',
      min_price: 810,
      currency: 'BRL',
    },
    {
      departure_date: '2027-09-17',
      calendar_day: '2026-12-02',
      min_price: 795,
      currency: 'BRL',
    },
  ],
  cheapest_departure: {
    departure_date: '2027-09-17',
    price: 795,
    currency: 'BRL',
    as_of_calendar_day: '2026-12-02',
  },
  best_buy_moments: [
    {
      departure_date: '2027-09-10',
      calendar_day: '2026-12-02',
      min_price: 880,
      currency: 'BRL',
    },
    {
      departure_date: '2027-09-17',
      calendar_day: '2026-12-02',
      min_price: 795,
      currency: 'BRL',
    },
  ],
}

export const sampleCollections: FareCollectionsResponse = {
  collections: [
    {
      origin: 'OPO',
      destination: 'GRU',
      collected_at: '2026-12-12T09:00:00Z',
      source: 'playwright-generic',
      trip_type: 'one_way',
      price_count: 2,
      departure_dates: ['2027-09-10', '2027-10-01'],
    },
    {
      origin: 'POA',
      destination: 'LIS',
      collected_at: '2026-12-11T12:00:00Z',
      source: 'test-seed',
      trip_type: 'one_way',
      price_count: 3,
      departure_dates: ['2027-09-10', '2027-09-17', '2027-10-01'],
    },
  ],
}

export const samplePoaLisCollections: FareCollectionsResponse = {
  collections: [sampleCollections.collections[1]],
}

export const emptyCollections: FareCollectionsResponse = {
  collections: [],
}

export const sampleOpoGruRows: FareCollectionRowsResponse = {
  source: 'playwright-generic',
  origin: 'OPO',
  destination: 'GRU',
  trip_type: 'one_way',
  collected_at: '2026-12-12T09:00:00Z',
  rows: [
    { departure_date: '2027-09-10', price: 1750, currency: 'BRL' },
    { departure_date: '2027-10-01', price: 1800, currency: 'BRL' },
  ],
}

export const samplePoaLisRows: FareCollectionRowsResponse = {
  source: 'test-seed',
  origin: 'POA',
  destination: 'LIS',
  trip_type: 'one_way',
  collected_at: '2026-12-11T12:00:00Z',
  rows: [
    { departure_date: '2027-09-10', price: 2750, currency: 'BRL' },
    { departure_date: '2027-09-17', price: 3000, currency: 'BRL' },
    { departure_date: '2027-10-01', price: 2650, currency: 'BRL' },
  ],
}

export const emptyPoaLisRows: FareCollectionRowsResponse = {
  ...samplePoaLisRows,
  rows: [],
}

const rankedDates = [
  '2027-09-01',
  '2027-09-02',
  '2027-09-03',
  '2027-09-04',
  '2027-09-05',
  '2027-09-06',
  '2027-09-07',
] as const

const rankedAverages: Record<(typeof rankedDates)[number], number> = {
  '2027-09-01': 30,
  '2027-09-02': 20,
  '2027-09-03': 40,
  '2027-09-04': 70,
  '2027-09-05': 60,
  '2027-09-06': 10,
  '2027-09-07': 50,
}

export const rankedDepartures: FareDeparturesResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: [...rankedDates],
}

export const rankedHistory: FareHistoryResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: [...rankedDates],
  series: rankedDates.flatMap((date) => [
    {
      departure_date: date,
      calendar_day: '2026-12-01',
      min_price: rankedAverages[date],
      currency: 'BRL',
    },
    {
      departure_date: date,
      calendar_day: '2026-12-02',
      min_price: rankedAverages[date],
      currency: 'BRL',
    },
  ]),
  cheapest_departure: {
    departure_date: '2027-09-06',
    price: 10,
    currency: 'BRL',
    as_of_calendar_day: '2026-12-02',
  },
  best_buy_moments: [
    {
      departure_date: '2027-09-06',
      calendar_day: '2026-12-01',
      min_price: 10,
      currency: 'BRL',
    },
  ],
}

const mixedDates = [
  '2027-09-01',
  '2027-09-02',
  '2027-09-03',
  '2027-09-04',
  '2027-09-05',
  '2027-09-06',
  '2027-09-07',
  '2027-09-08',
  '2027-09-09',
  '2027-09-10',
  '2027-09-11',
] as const

export const mixedColorDepartures: FareDeparturesResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: [...mixedDates],
}

export const mixedColorHistory: FareHistoryResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: [...mixedDates],
  series: [
    { departure_date: '2027-09-01', calendar_day: '2026-12-01', min_price: 80, currency: 'BRL' },
    { departure_date: '2027-09-02', calendar_day: '2026-12-01', min_price: 80, currency: 'BRL' },
    { departure_date: '2027-09-03', calendar_day: '2026-12-01', min_price: 200, currency: 'BRL' },
    { departure_date: '2027-09-04', calendar_day: '2026-12-01', min_price: 90, currency: 'BRL' },
    { departure_date: '2027-09-05', calendar_day: '2026-12-01', min_price: 90, currency: 'BRL' },
    { departure_date: '2027-09-06', calendar_day: '2026-12-01', min_price: 90, currency: 'BRL' },
    { departure_date: '2027-09-07', calendar_day: '2026-12-01', min_price: 150, currency: 'BRL' },
    { departure_date: '2027-09-08', calendar_day: '2026-12-01', min_price: 150, currency: 'BRL' },
    { departure_date: '2027-09-09', calendar_day: '2026-12-01', min_price: 150, currency: 'BRL' },
    { departure_date: '2027-09-10', calendar_day: '2026-12-01', min_price: 200, currency: 'BRL' },
    { departure_date: '2027-09-11', calendar_day: '2026-12-01', min_price: 200, currency: 'BRL' },
    { departure_date: '2027-09-01', calendar_day: '2026-12-02', min_price: 40, currency: 'BRL' },
    { departure_date: '2027-09-02', calendar_day: '2026-12-02', min_price: 40, currency: 'BRL' },
    { departure_date: '2027-09-03', calendar_day: '2026-12-02', min_price: 40, currency: 'BRL' },
    { departure_date: '2027-09-04', calendar_day: '2026-12-02', min_price: 40, currency: 'BRL' },
  ],
  cheapest_departure: {
    departure_date: '2027-09-01',
    price: 40,
    currency: 'BRL',
    as_of_calendar_day: '2026-12-02',
  },
  best_buy_moments: [],
}

export const paginatedDepartures: FareDeparturesResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: ['2027-09-17', '2027-10-01'],
}

export const paginatedHistory: FareHistoryResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: ['2027-09-17', '2027-10-01'],
  series: [
    {
      departure_date: '2027-09-17',
      calendar_day: '2026-12-01',
      min_price: 810,
      currency: 'BRL',
    },
    {
      departure_date: '2027-09-17',
      calendar_day: '2026-12-02',
      min_price: 795,
      currency: 'BRL',
    },
    {
      departure_date: '2027-10-01',
      calendar_day: '2026-12-01',
      min_price: 980,
      currency: 'BRL',
    },
    {
      departure_date: '2027-10-01',
      calendar_day: '2026-12-02',
      min_price: 960,
      currency: 'BRL',
    },
  ],
  cheapest_departure: {
    departure_date: '2027-09-17',
    price: 795,
    currency: 'BRL',
    as_of_calendar_day: '2026-12-02',
  },
  best_buy_moments: [],
}

export const emptyHistory: FareHistoryResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: ['2027-09-10', '2027-09-17'],
  series: [],
  cheapest_departure: null,
  best_buy_moments: [],
}
