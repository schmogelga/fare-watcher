import { formatDisplayDate } from '../displayDates'

export type DeleteTrackingTarget = {
  id: number
  origin: string
  destination: string
  from_date: string
  to_date: string
}

export type DeleteTrackingConfirmProps = {
  route: DeleteTrackingTarget
  busy: boolean
  onCancel: () => void
  onConfirm: () => void
}

export function DeleteTrackingConfirm({
  route,
  busy,
  onCancel,
  onConfirm,
}: DeleteTrackingConfirmProps) {
  return (
    <div
      className="panel clear-confirm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="delete-tracking-title"
      data-testid="delete-tracking-confirm"
    >
      <h2 id="delete-tracking-title">
        Delete tracking {route.origin} → {route.destination} ({formatDisplayDate(route.from_date)} →{' '}
        {formatDisplayDate(route.to_date)})
      </h2>
      <p>
        This removes only that tracking registration and stops future scheduled Collect for it.
        Collected fares, Results history, and Collect runs with saved scraper logs stay.
      </p>
      <div className="actions">
        <button
          type="button"
          data-testid="delete-tracking-cancel"
          onClick={onCancel}
          disabled={busy}
        >
          Cancel
        </button>
        <button
          type="button"
          className="danger"
          data-testid="delete-tracking-submit"
          onClick={onConfirm}
          disabled={busy}
        >
          {busy ? 'Deleting…' : 'Confirm'}
        </button>
      </div>
    </div>
  )
}
