import type {
  AirportsResponse,
  CollectImportedResponse,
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

export const emptyHistory: FareHistoryResponse = {
  origin: 'POA',
  destination: 'LIS',
  departure_dates: ['2027-09-10', '2027-09-17'],
  series: [],
  cheapest_departure: null,
  best_buy_moments: [],
}
