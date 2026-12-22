import type { FareCollection } from '../api/types'

export type CollectionsTableProps = {
  collections: FareCollection[]
}

export function CollectionsTable({ collections }: CollectionsTableProps) {
  return (
    <div className="panel collections-panel">
      <h2>Stored collections</h2>
      <table className="collections-table" data-testid="collections-table">
        <thead>
          <tr>
            <th scope="col">Route</th>
            <th scope="col">Collected at</th>
            <th scope="col">Source</th>
            <th scope="col">Prices</th>
            <th scope="col">Departure dates</th>
          </tr>
        </thead>
        <tbody>
          {collections.map((collection) => (
            <tr
              key={`${collection.source}|${collection.origin}|${collection.destination}|${collection.trip_type}|${collection.collected_at}`}
            >
              <td>
                {collection.origin} → {collection.destination}
              </td>
              <td>{collection.collected_at}</td>
              <td>{collection.source}</td>
              <td>{collection.price_count}</td>
              <td>{collection.departure_dates.join(', ')}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
