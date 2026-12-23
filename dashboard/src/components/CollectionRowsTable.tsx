import type { FareCollectionRow } from '../api/types'
import { formatDisplayDate, formatDisplayTimestamp } from '../displayDates'

export type CollectionRowsTableProps = {
  origin: string
  destination: string
  collectedAt: string
  rows: FareCollectionRow[]
}

export function CollectionRowsTable({
  origin,
  destination,
  collectedAt,
  rows,
}: CollectionRowsTableProps) {
  return (
    <div className="panel collections-panel" data-testid="collection-rows">
      <h2>
        Rows for {origin} → {destination} at {formatDisplayTimestamp(collectedAt)}
      </h2>
      <table className="collections-table">
        <thead>
          <tr>
            <th scope="col">Departure date</th>
            <th scope="col">Price</th>
            <th scope="col">Currency</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.departure_date}>
              <td>{formatDisplayDate(row.departure_date)}</td>
              <td>{row.price}</td>
              <td>{row.currency}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
