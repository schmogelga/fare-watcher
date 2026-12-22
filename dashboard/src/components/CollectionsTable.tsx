import { collectionKey } from '../api/collections'
import type { FareCollection } from '../api/types'

export type CollectionsTableProps = {
  collections: FareCollection[]
  openKey: string | null
  onOpen: (collection: FareCollection) => void
  onClose: () => void
}

export function CollectionsTable({
  collections,
  openKey,
  onOpen,
  onClose,
}: CollectionsTableProps) {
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
            <th scope="col">Rows</th>
          </tr>
        </thead>
        <tbody>
          {collections.map((collection) => {
            const key = collectionKey(collection)
            const open = openKey === key
            return (
              <tr key={key}>
                <td>
                  {collection.origin} → {collection.destination}
                </td>
                <td>{collection.collected_at}</td>
                <td>{collection.source}</td>
                <td>{collection.price_count}</td>
                <td>{collection.departure_dates.join(', ')}</td>
                <td>
                  {open ? (
                    <button type="button" data-testid="close-collection" onClick={onClose}>
                      Close
                    </button>
                  ) : (
                    <button
                      type="button"
                      data-testid={`open-collection-${collection.origin}-${collection.destination}-${collection.collected_at}`}
                      onClick={() => onOpen(collection)}
                    >
                      Open
                    </button>
                  )}
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}
