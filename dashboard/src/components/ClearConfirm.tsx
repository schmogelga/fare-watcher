import { formatDisplayTimestamp } from '../displayDates'

export type ClearSlice =
  | {
      kind: 'collection'
      origin: string
      destination: string
      collectedAt: string
      source: string
      tripType: string
    }
  | { kind: 'route'; origin: string; destination: string }
  | { kind: 'all' }

export type ClearConfirmProps = {
  slice: ClearSlice
  busy: boolean
  onCancel: () => void
  onConfirm: () => void
}

function clearSliceTitle(slice: ClearSlice): string {
  if (slice.kind === 'collection') {
    return `Clear this collection ${slice.origin} → ${slice.destination} at ${formatDisplayTimestamp(slice.collectedAt)}`
  }
  if (slice.kind === 'route') {
    return `Clear this route ${slice.origin} → ${slice.destination}`
  }
  return 'Clear all fare prices'
}

export function ClearConfirm({ slice, busy, onCancel, onConfirm }: ClearConfirmProps) {
  return (
    <div
      className="panel clear-confirm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="clear-confirm-title"
      data-testid="clear-confirm"
    >
      <h2 id="clear-confirm-title">{clearSliceTitle(slice)}</h2>
      <p>
        {slice.kind === 'collection'
          ? `This removes the stored prices for ${slice.origin} → ${slice.destination} collected at ${slice.collectedAt} from ${slice.source}.`
          : null}
        {slice.kind === 'route'
          ? `This removes every stored fare price for ${slice.origin} → ${slice.destination}.`
          : null}
        {slice.kind === 'all' ? 'This removes every stored fare price.' : null} Snapshot files in
        incoming, processed, and quarantine stay. The airport catalog stays.
      </p>
      <div className="actions">
        <button type="button" data-testid="clear-confirm-cancel" onClick={onCancel} disabled={busy}>
          Cancel
        </button>
        <button
          type="button"
          className="danger"
          data-testid="clear-confirm-submit"
          onClick={onConfirm}
          disabled={busy}
        >
          {busy ? 'Clearing…' : 'Confirm'}
        </button>
      </div>
    </div>
  )
}
