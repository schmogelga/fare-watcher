import { describe, expect, it } from 'vitest'
import { buildHistoryUrl } from './fareHistory'

describe('buildHistoryUrl', () => {
  it('uppercases route codes and repeats departure_date', () => {
    const url = buildHistoryUrl(
      {
        origin: 'poa',
        destination: 'lis',
        departureDates: ['2027-09-10', '2027-09-17'],
      },
      'http://127.0.0.1:8080',
    )

    expect(url).toBe(
      'http://127.0.0.1:8080/v1/fares/history?origin=POA&destination=LIS&departure_date=2027-09-10&departure_date=2027-09-17',
    )
  })
})
