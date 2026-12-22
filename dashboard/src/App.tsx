import { useEffect, useState } from 'react'
import { fetchAirports } from './api/airports'
import { FareApiError, fetchFareHistory } from './api/fareHistory'
import type { Airport, FareHistoryResponse } from './api/types'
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

type TabId = 'results' | 'control'

function App() {
  const [tab, setTab] = useState<TabId>('results')
  const [airports, setAirports] = useState<Airport[]>([])
  const [airportsError, setAirportsError] = useState<string | null>(null)

  const [resultsOrigin, setResultsOrigin] = useState('POA')
  const [resultsDestination, setResultsDestination] = useState('LIS')
  const [controlOrigin, setControlOrigin] = useState('POA')
  const [controlDestination, setControlDestination] = useState('LIS')
  const [departureDates, setDepartureDates] = useState<string[]>([
    '2027-09-10',
    '2027-09-17',
  ])
  const [loadState, setLoadState] = useState<LoadState>({ status: 'idle' })

  useEffect(() => {
    let cancelled = false
    fetchAirports()
      .then((rows) => {
        if (!cancelled) {
          setAirports(rows)
          setAirportsError(null)
        }
      })
      .catch((caught: unknown) => {
        if (cancelled) {
          return
        }
        const message =
          caught instanceof FareApiError
            ? caught.status === 0
              ? `Could not reach the Core API (${caught.message}). Is it running on localhost?`
              : `API error (${caught.status}): ${caught.message}`
            : caught instanceof Error
              ? caught.message
              : 'Unknown error'
        setAirportsError(message)
      })
    return () => {
      cancelled = true
    }
  }, [])

  const canLoad =
    resultsOrigin.trim().length > 0 &&
    resultsDestination.trim().length > 0 &&
    departureDates.length >= 2

  async function loadHistory() {
    if (!canLoad) {
      return
    }
    setLoadState({ status: 'loading' })
    try {
      const data = await fetchFareHistory({
        origin: resultsOrigin,
        destination: resultsDestination,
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

      <div className="tabs" role="tablist" aria-label="Dashboard sections">
        <button
          type="button"
          role="tab"
          id="tab-results"
          aria-selected={tab === 'results'}
          aria-controls="panel-results"
          className={tab === 'results' ? 'tab active' : 'tab'}
          onClick={() => setTab('results')}
        >
          Results
        </button>
        <button
          type="button"
          role="tab"
          id="tab-control"
          aria-selected={tab === 'control'}
          aria-controls="panel-control"
          className={tab === 'control' ? 'tab active' : 'tab'}
          onClick={() => setTab('control')}
        >
          Control
        </button>
      </div>

      {airportsError ? (
        <StatusMessage kind="error" title="Could not load airports">
          {airportsError}
        </StatusMessage>
      ) : null}

      <div
        role="tabpanel"
        id="panel-results"
        aria-labelledby="tab-results"
        hidden={tab !== 'results'}
      >
        <form
          className="controls"
          onSubmit={(event) => {
            event.preventDefault()
            void loadHistory()
          }}
        >
          <RouteForm
            idPrefix="Results"
            origin={resultsOrigin}
            destination={resultsDestination}
            airports={airports}
            onOriginChange={setResultsOrigin}
            onDestinationChange={setResultsDestination}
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

      <div
        role="tabpanel"
        id="panel-control"
        aria-labelledby="tab-control"
        hidden={tab !== 'control'}
      >
        <RouteForm
          idPrefix="Control"
          origin={controlOrigin}
          destination={controlDestination}
          airports={airports}
          onOriginChange={setControlOrigin}
          onDestinationChange={setControlDestination}
        />
        <p className="hint">
          This collection route is independent of the Results query.
        </p>
      </div>
    </div>
  )
}

export default App
