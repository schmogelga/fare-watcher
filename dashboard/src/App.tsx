import { useState } from 'react'
import { FareApiError, fetchFareHistory } from './api/fareHistory'
import type { FareHistoryResponse } from './api/types'
import { DepartureDatePicker } from './components/DepartureDatePicker'
import { FareChart } from './components/FareChart'
import { InsightsPanel } from './components/InsightsPanel'
import { RouteForm } from './components/RouteForm'
import { StatusMessage } from './components/StatusMessage'
import './App.css'

type LoadState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'ready'; data: FareHistoryResponse }
  | { status: 'error'; message: string }
  | { status: 'empty'; data: FareHistoryResponse }

function App() {
  const [origin, setOrigin] = useState('POA')
  const [destination, setDestination] = useState('LIS')
  const [departureDates, setDepartureDates] = useState<string[]>([
    '2027-09-10',
    '2027-09-17',
  ])
  const [loadState, setLoadState] = useState<LoadState>({ status: 'idle' })

  const canLoad =
    origin.trim().length > 0 &&
    destination.trim().length > 0 &&
    departureDates.length >= 2

  async function loadHistory() {
    if (!canLoad) {
      return
    }
    setLoadState({ status: 'loading' })
    try {
      const data = await fetchFareHistory({
        origin,
        destination,
        departureDates,
      })
      if (data.series.length === 0) {
        setLoadState({ status: 'empty', data })
      } else {
        setLoadState({ status: 'ready', data })
      }
    } catch (caught: unknown) {
      let message = 'Unknown error'
      if (caught instanceof FareApiError) {
        message =
          caught.status === 0
            ? `Could not reach the Core API (${caught.message}). Is it running on localhost?`
            : `API error (${caught.status}): ${caught.message}`
      } else if (caught instanceof Error) {
        message = caught.message
      }
      setLoadState({ status: 'error', message })
    }
  }

  return (
    <div className="app-shell">
      <header className="app-header">
        <p className="brand">Fare Watcher</p>
        <h1>Fare history dashboard</h1>
        <p className="lede">
          Compare price trends for one route across multiple departure dates.
        </p>
      </header>

      <form
        className="controls"
        onSubmit={(event) => {
          event.preventDefault()
          void loadHistory()
        }}
      >
        <RouteForm
          origin={origin}
          destination={destination}
          onOriginChange={setOrigin}
          onDestinationChange={setDestination}
          disabled={loadState.status === 'loading'}
        />
        <DepartureDatePicker
          dates={departureDates}
          onChange={setDepartureDates}
          disabled={loadState.status === 'loading'}
        />
        <div className="actions">
          <button type="submit" disabled={!canLoad || loadState.status === 'loading'}>
            {loadState.status === 'loading' ? 'Loading…' : 'Load history'}
          </button>
          {!canLoad ? (
            <p className="hint" data-testid="selection-hint">
              Enter origin, destination, and at least two departure dates.
            </p>
          ) : null}
        </div>
      </form>

      {loadState.status === 'idle' ? (
        <StatusMessage kind="info" title="Ready when you are">
          Choose a route and departure dates, then load history from the Core API.
        </StatusMessage>
      ) : null}

      {loadState.status === 'error' ? (
        <StatusMessage kind="error" title="Could not load fare history">
          {loadState.message}
        </StatusMessage>
      ) : null}

      {loadState.status === 'empty' ? (
        <>
          <StatusMessage kind="empty" title="No fare history for this selection">
            The Core API returned no series points for {loadState.data.origin} →{' '}
            {loadState.data.destination}. Import snapshots into Core, then try again.
          </StatusMessage>
          <InsightsPanel
            cheapest={loadState.data.cheapest_departure}
            bestBuys={loadState.data.best_buy_moments}
          />
        </>
      ) : null}

      {loadState.status === 'ready' ? (
        <>
          <InsightsPanel
            cheapest={loadState.data.cheapest_departure}
            bestBuys={loadState.data.best_buy_moments}
          />
          <FareChart
            series={loadState.data.series}
            departureDates={loadState.data.departure_dates}
          />
        </>
      ) : null}
    </div>
  )
}

export default App
