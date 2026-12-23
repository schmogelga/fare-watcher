import { useEffect, useRef, useState } from 'react'
import { fetchAirports } from './api/airports'
import {
  collectionKey,
  deleteAllFares,
  deleteCollection,
  deleteRouteFares,
  fetchCollectionRows,
  fetchCollections,
} from './api/collections'
import { postCollect } from './api/collect'
import {
  deleteCollectTime,
  fetchCollectTimes,
  normalizeCollectTime,
  patchCollectTime,
  postCollectTime,
} from './api/collectTimes'
import { fetchCollectRuns, type CollectRunWindow } from './api/collectRuns'
import { postIncomingImport } from './api/incomingImport'
import {
  deleteTrackedRoute,
  fetchTrackedRoutes,
  postTrackedRoute,
} from './api/trackedRoutes'
import { fetchFareDepartures } from './api/fareDepartures'
import { FareApiError, fetchFareHistory } from './api/fareHistory'
import type {
  Airport,
  CollectImportedResponse,
  CollectRun,
  IncomingImportResponse,
  FareCollection,
  FareCollectionRow,
  FareHistoryResponse,
  TrackedRoute,
} from './api/types'
import { isKnownRoute } from './catalog'
import { ClearConfirm, type ClearSlice } from './components/ClearConfirm'
import { DeleteTrackingConfirm } from './components/DeleteTrackingConfirm'
import { CollectionRowsTable } from './components/CollectionRowsTable'
import { CollectionsTable } from './components/CollectionsTable'
import { DateRangePicker } from './components/DateRangePicker'
import { DepartureDateColors } from './components/DepartureDateColors'
import { FareChart } from './components/FareChart'
import { InsightsPanel } from './components/InsightsPanel'
import { RouteForm } from './components/RouteForm'
import { StatusMessage } from './components/StatusMessage'
import {
  datesInInclusiveRange,
  isInvertedRange,
  isValidInclusiveRange,
  type DateRange,
} from './dateRange'
import {
  formatDatesInText,
  formatDisplayDate,
  formatDisplayTimestamp,
  formatRouteWindow,
} from './displayDates'
import './App.css'

type LoadState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'ready'; data: FareHistoryResponse }
  | { status: 'error'; message: string }
  | { status: 'empty'; data: FareHistoryResponse }

type CollectState =
  | { status: 'idle' }
  | { status: 'running'; route: CollectRunWindow }
  | { status: 'success'; data: CollectImportedResponse }
  | { status: 'error'; message: string }

type ImportState =
  | { status: 'idle' }
  | { status: 'running' }
  | { status: 'success'; data: IncomingImportResponse }
  | { status: 'error'; message: string }

type CollectTimesState =
  | { status: 'idle' }
  | { status: 'loading'; trackedRouteId: number }
  | { status: 'ready'; trackedRouteId: number; timezone: string; times: string[] }
  | { status: 'error'; trackedRouteId: number; message: string }

type CollectTimesMutationState =
  | { status: 'idle' }
  | { status: 'running' }
  | { status: 'success'; message: string }
  | { status: 'error'; message: string }

type TrackedRoutesState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'ready'; routes: TrackedRoute[] }
  | { status: 'empty' }
  | { status: 'error'; message: string }

type RegisterState =
  | { status: 'idle' }
  | { status: 'running' }
  | { status: 'success'; route: TrackedRoute }
  | { status: 'error'; message: string }

type CollectRunsState =
  | { status: 'idle' }
  | { status: 'loading'; route: CollectRunWindow }
  | { status: 'ready'; route: CollectRunWindow; runs: CollectRun[] }
  | { status: 'empty'; route: CollectRunWindow }
  | { status: 'error'; route: CollectRunWindow; message: string }

type DeleteTrackingState =
  | { status: 'idle' }
  | { status: 'confirming'; route: TrackedRoute }
  | { status: 'running'; route: TrackedRoute }
  | { status: 'success'; route: TrackedRoute }
  | { status: 'error'; message: string }

type RecordsState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'ready'; collections: FareCollection[] }
  | { status: 'error'; message: string }
  | { status: 'empty' }

type RowsState =
  | { status: 'idle' }
  | { status: 'loading'; collection: FareCollection }
  | { status: 'ready'; collection: FareCollection; rows: FareCollectionRow[] }
  | { status: 'empty'; collection: FareCollection }
  | { status: 'error'; collection: FareCollection; message: string }

type ClearState =
  | { status: 'idle' }
  | { status: 'confirming'; slice: ClearSlice }
  | { status: 'running'; slice: ClearSlice }
  | { status: 'success'; deletedRows: number }
  | { status: 'error'; message: string }

type TabId = 'results' | 'control' | 'records'

function shownResultsRoute(loadState: LoadState): { origin: string; destination: string } | null {
  if (loadState.status === 'ready' || loadState.status === 'empty') {
    return { origin: loadState.data.origin, destination: loadState.data.destination }
  }
  return null
}

function sliceTouchesShownRoute(
  slice: ClearSlice,
  shown: { origin: string; destination: string } | null,
): boolean {
  if (!shown) {
    return false
  }
  if (slice.kind === 'all') {
    return true
  }
  return (
    slice.origin.trim().toUpperCase() === shown.origin &&
    slice.destination.trim().toUpperCase() === shown.destination
  )
}

const DEFAULT_RANGE: DateRange = {
  start: '2027-08-01',
  end: '2027-10-31',
}

function apiErrorMessage(caught: unknown): string {
  if (caught instanceof FareApiError) {
    return caught.status === 0
      ? `Could not reach the Core API (${caught.message}). Is it running on localhost?`
      : `API error (${caught.status}): ${caught.message}`
  }
  if (caught instanceof Error) {
    return caught.message
  }
  return 'Unknown error'
}

function emptyHistory(origin: string, destination: string): FareHistoryResponse {
  return {
    origin,
    destination,
    departure_dates: [],
    series: [],
    cheapest_departure: null,
    best_buy_moments: [],
  }
}

function App() {
  const [tab, setTab] = useState<TabId>('results')
  const [airports, setAirports] = useState<Airport[]>([])
  const [airportsError, setAirportsError] = useState<string | null>(null)

  const [resultsOrigin, setResultsOrigin] = useState('POA')
  const [resultsDestination, setResultsDestination] = useState('LIS')
  const [resultsRange, setResultsRange] = useState<DateRange>(DEFAULT_RANGE)
  const [controlOrigin, setControlOrigin] = useState('POA')
  const [controlDestination, setControlDestination] = useState('LIS')
  const [controlRange, setControlRange] = useState<DateRange>(DEFAULT_RANGE)
  const [recordsOrigin, setRecordsOrigin] = useState('')
  const [recordsDestination, setRecordsDestination] = useState('')
  const [loadState, setLoadState] = useState<LoadState>({ status: 'idle' })
  const [collectState, setCollectState] = useState<CollectState>({ status: 'idle' })
  const [importState, setImportState] = useState<ImportState>({ status: 'idle' })
  const [collectTimesState, setCollectTimesState] = useState<CollectTimesState>({
    status: 'idle',
  })
  const [collectTimesMutation, setCollectTimesMutation] = useState<CollectTimesMutationState>({
    status: 'idle',
  })
  const [newCollectTime, setNewCollectTime] = useState('12:00')
  const [collectTimeEdits, setCollectTimeEdits] = useState<Record<string, string>>({})
  const [trackedRoutesState, setTrackedRoutesState] = useState<TrackedRoutesState>({
    status: 'idle',
  })
  const [registerState, setRegisterState] = useState<RegisterState>({ status: 'idle' })
  const [selectedTrackedRoute, setSelectedTrackedRoute] = useState<TrackedRoute | null>(null)
  const [collectRunsState, setCollectRunsState] = useState<CollectRunsState>({ status: 'idle' })
  const [collectTimesOpen, setCollectTimesOpen] = useState(false)
  const [collectRunsOpen, setCollectRunsOpen] = useState(false)
  const [deleteTrackingState, setDeleteTrackingState] = useState<DeleteTrackingState>({
    status: 'idle',
  })
  const [openedRunId, setOpenedRunId] = useState<number | null>(null)
  const [trackedRoutesReload, setTrackedRoutesReload] = useState(0)
  const [recordsState, setRecordsState] = useState<RecordsState>({ status: 'idle' })
  const [rowsState, setRowsState] = useState<RowsState>({ status: 'idle' })
  const [clearState, setClearState] = useState<ClearState>({ status: 'idle' })
  const [recordsReload, setRecordsReload] = useState(0)
  const rowsRequest = useRef(0)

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
        setAirportsError(apiErrorMessage(caught))
      })
    return () => {
      cancelled = true
    }
  }, [])

  const canLoad =
    resultsOrigin.trim().length > 0 &&
    resultsDestination.trim().length > 0 &&
    isValidInclusiveRange(resultsRange)

  async function loadHistory() {
    if (!canLoad) {
      return
    }
    setLoadState({ status: 'loading' })
    try {
      const inventory = await fetchFareDepartures({
        origin: resultsOrigin,
        destination: resultsDestination,
      })
      const departureDates = datesInInclusiveRange(inventory.departure_dates, resultsRange)
      if (departureDates.length === 0) {
        setLoadState({
          status: 'empty',
          data: emptyHistory(
            resultsOrigin.trim().toUpperCase(),
            resultsDestination.trim().toUpperCase(),
          ),
        })
        return
      }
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
      setLoadState({ status: 'error', message: apiErrorMessage(caught) })
    }
  }

  const recordsOriginSet = recordsOrigin.trim().length > 0
  const recordsDestinationSet = recordsDestination.trim().length > 0
  const recordsFilterComplete = recordsOriginSet && recordsDestinationSet
  const recordsFilterEmpty = !recordsOriginSet && !recordsDestinationSet
  const recordsFilterPartial = recordsOriginSet !== recordsDestinationSet

  useEffect(() => {
    if (tab !== 'records') {
      return
    }
    if (recordsFilterPartial) {
      return
    }
    let cancelled = false
    setRecordsState({ status: 'loading' })
    const query = recordsFilterComplete
      ? { origin: recordsOrigin, destination: recordsDestination }
      : {}
    fetchCollections(query)
      .then((collections) => {
        if (cancelled) {
          return
        }
        if (collections.length === 0) {
          setRecordsState({ status: 'empty' })
        } else {
          setRecordsState({ status: 'ready', collections })
        }
        setRowsState((current) => {
          if (current.status === 'idle') {
            return current
          }
          const stillListed = collections.some(
            (collection) => collectionKey(collection) === collectionKey(current.collection),
          )
          return stillListed ? current : { status: 'empty', collection: current.collection }
        })
      })
      .catch((caught: unknown) => {
        if (!cancelled) {
          setRecordsState({ status: 'error', message: apiErrorMessage(caught) })
        }
      })
    return () => {
      cancelled = true
    }
  }, [
    tab,
    recordsOrigin,
    recordsDestination,
    recordsFilterComplete,
    recordsFilterPartial,
    recordsReload,
  ])

  function clearRecordsFilter() {
    setRecordsOrigin('')
    setRecordsDestination('')
    setRowsState({ status: 'idle' })
    setClearState({ status: 'idle' })
  }

  function requestClear(slice: ClearSlice) {
    setClearState({ status: 'confirming', slice })
  }

  function cancelClear() {
    setClearState({ status: 'idle' })
  }

  async function confirmClear() {
    if (clearState.status !== 'confirming') {
      return
    }
    const slice = clearState.slice
    setClearState({ status: 'running', slice })
    try {
      const result =
        slice.kind === 'collection'
          ? await deleteCollection({
              source: slice.source,
              origin: slice.origin,
              destination: slice.destination,
              trip_type: slice.tripType,
              collected_at: slice.collectedAt,
            })
          : slice.kind === 'route'
            ? await deleteRouteFares(slice.origin, slice.destination)
            : await deleteAllFares()
      setRowsState({ status: 'idle' })
      setRecordsReload((value) => value + 1)
      setClearState({ status: 'success', deletedRows: result.deleted_rows })
      if (sliceTouchesShownRoute(slice, shownResultsRoute(loadState))) {
        void loadHistory()
      }
    } catch (caught: unknown) {
      setClearState({ status: 'error', message: apiErrorMessage(caught) })
    }
  }

  function closeCollection() {
    rowsRequest.current += 1
    setRowsState({ status: 'idle' })
  }

  async function openCollection(collection: FareCollection) {
    const requestId = ++rowsRequest.current
    setRowsState({ status: 'loading', collection })
    try {
      const data = await fetchCollectionRows(collection)
      if (requestId !== rowsRequest.current) {
        return
      }
      if (collectionKey(data) !== collectionKey(collection)) {
        setRowsState({
          status: 'error',
          collection,
          message: 'Core returned rows for a different collection.',
        })
        return
      }
      if (!Array.isArray(data.rows) || data.rows.length === 0) {
        setRowsState({ status: 'empty', collection })
        return
      }
      setRowsState({ status: 'ready', collection, rows: data.rows })
    } catch (caught: unknown) {
      if (requestId !== rowsRequest.current) {
        return
      }
      setRowsState({ status: 'error', collection, message: apiErrorMessage(caught) })
    }
  }

  const controlWindowReady = isValidInclusiveRange(controlRange)
  const controlRouteKnown = isKnownRoute(airports, controlOrigin, controlDestination)
  const controlBusy =
    collectState.status === 'running' ||
    importState.status === 'running' ||
    registerState.status === 'running' ||
    deleteTrackingState.status === 'running' ||
    collectTimesMutation.status === 'running'
  const canCollect = controlRouteKnown && controlWindowReady && !controlBusy
  const canImport = !controlBusy
  const canRegister = controlRouteKnown && controlWindowReady && !controlBusy

  useEffect(() => {
    if (tab !== 'control' || !selectedTrackedRoute) {
      setCollectTimesState({ status: 'idle' })
      setCollectTimesMutation({ status: 'idle' })
      setCollectTimeEdits({})
      return
    }
    let cancelled = false
    const trackedRouteId = selectedTrackedRoute.id
    setCollectTimesState({ status: 'loading', trackedRouteId })
    setCollectTimesMutation({ status: 'idle' })
    fetchCollectTimes(trackedRouteId)
      .then((body) => {
        if (!cancelled) {
          setCollectTimesState({
            status: 'ready',
            trackedRouteId,
            timezone: body.timezone,
            times: body.times,
          })
          setCollectTimeEdits(Object.fromEntries(body.times.map((time) => [time, time])))
        }
      })
      .catch((caught: unknown) => {
        if (!cancelled) {
          setCollectTimesState({
            status: 'error',
            trackedRouteId,
            message: apiErrorMessage(caught),
          })
        }
      })
    return () => {
      cancelled = true
    }
  }, [tab, selectedTrackedRoute])

  useEffect(() => {
    if (tab !== 'control') {
      return
    }
    let cancelled = false
    setTrackedRoutesState({ status: 'loading' })
    fetchTrackedRoutes()
      .then((routes) => {
        if (cancelled) {
          return
        }
        if (routes.length === 0) {
          setTrackedRoutesState({ status: 'empty' })
        } else {
          setTrackedRoutesState({ status: 'ready', routes })
        }
        setSelectedTrackedRoute((current) => {
          if (!current) {
            return current
          }
          return routes.find((route) => route.id === current.id) ?? null
        })
      })
      .catch((caught: unknown) => {
        if (!cancelled) {
          setTrackedRoutesState({ status: 'error', message: apiErrorMessage(caught) })
        }
      })
    return () => {
      cancelled = true
    }
  }, [tab, trackedRoutesReload])

  useEffect(() => {
    if (!selectedTrackedRoute) {
      setCollectRunsState({ status: 'idle' })
      setOpenedRunId(null)
      return
    }
    let cancelled = false
    const route = selectedTrackedRoute
    setCollectRunsState({ status: 'loading', route })
    fetchCollectRuns(route.id)
      .then((runs) => {
        if (cancelled) {
          return
        }
        if (runs.length === 0) {
          setCollectRunsState({ status: 'empty', route })
        } else {
          setCollectRunsState({ status: 'ready', route, runs })
        }
      })
      .catch((caught: unknown) => {
        if (!cancelled) {
          setCollectRunsState({
            status: 'error',
            route,
            message: apiErrorMessage(caught),
          })
        }
      })
    return () => {
      cancelled = true
    }
  }, [selectedTrackedRoute, collectState, importState, trackedRoutesReload])

  async function runCollect(route?: CollectRunWindow) {
    const window = route ?? {
      origin: controlOrigin,
      destination: controlDestination,
      from_date: controlRange.start,
      to_date: controlRange.end,
    }
    if (!route && !canCollect) {
      return
    }
    if (route && controlBusy) {
      return
    }
    setCollectState({ status: 'running', route: window })
    try {
      const data = await postCollect({
        origin: window.origin,
        destination: window.destination,
        from_date: window.from_date,
        to_date: window.to_date,
      })
      setCollectState({ status: 'success', data })
    } catch (caught: unknown) {
      setCollectState({ status: 'error', message: apiErrorMessage(caught) })
    }
  }

  async function runTrackedCollect(route: TrackedRoute) {
    if (controlBusy) {
      return
    }
    if (selectedTrackedRoute?.id !== route.id) {
      selectTrackedRoute(route)
    }
    await runCollect(route)
  }

  async function runRegisterTrackedRoute() {
    if (!canRegister) {
      return
    }
    setRegisterState({ status: 'running' })
    try {
      const route = await postTrackedRoute({
        origin: controlOrigin,
        destination: controlDestination,
        from_date: controlRange.start,
        to_date: controlRange.end,
      })
      setRegisterState({ status: 'success', route })
      setTrackedRoutesReload((value) => value + 1)
      selectTrackedRoute(route)
    } catch (caught: unknown) {
      setRegisterState({ status: 'error', message: apiErrorMessage(caught) })
    }
  }

  function selectTrackedRoute(route: TrackedRoute) {
    setOpenedRunId(null)
    setCollectTimesOpen(false)
    setCollectRunsOpen(false)
    setSelectedTrackedRoute(route)
  }

  function requestDeleteTracking(route: TrackedRoute) {
    setDeleteTrackingState({ status: 'confirming', route })
  }

  function cancelDeleteTracking() {
    setDeleteTrackingState({ status: 'idle' })
  }

  async function confirmDeleteTracking() {
    if (deleteTrackingState.status !== 'confirming') {
      return
    }
    const route = deleteTrackingState.route
    setDeleteTrackingState({ status: 'running', route })
    try {
      await deleteTrackedRoute(route.id)
      setDeleteTrackingState({ status: 'success', route })
      setRegisterState((current) =>
        current.status === 'success' && current.route.id === route.id ? { status: 'idle' } : current,
      )
      setSelectedTrackedRoute((current) => (current?.id === route.id ? null : current))
      setCollectTimesOpen(false)
      setCollectRunsOpen(false)
      setOpenedRunId(null)
      setTrackedRoutesReload((value) => value + 1)
    } catch (caught: unknown) {
      setDeleteTrackingState({ status: 'error', message: apiErrorMessage(caught) })
    }
  }

  function applyCollectTimes(body: { tracked_route_id: number; timezone: string; times: string[] }) {
    setCollectTimesState({
      status: 'ready',
      trackedRouteId: body.tracked_route_id,
      timezone: body.timezone,
      times: body.times,
    })
    setCollectTimeEdits(Object.fromEntries(body.times.map((time) => [time, time])))
  }

  async function runAddCollectTime() {
    if (!selectedTrackedRoute) {
      return
    }
    const time = normalizeCollectTime(newCollectTime)
    if (!time) {
      setCollectTimesMutation({ status: 'error', message: 'Enter a time as HH:mm.' })
      return
    }
    setCollectTimesMutation({ status: 'running' })
    try {
      const body = await postCollectTime(selectedTrackedRoute.id, time)
      applyCollectTimes(body)
      setCollectTimesMutation({ status: 'success', message: `Added ${time} ${body.timezone}.` })
    } catch (caught: unknown) {
      setCollectTimesMutation({ status: 'error', message: apiErrorMessage(caught) })
    }
  }

  async function runEditCollectTime(from: string) {
    if (!selectedTrackedRoute || collectTimesState.status !== 'ready') {
      return
    }
    const to = normalizeCollectTime(collectTimeEdits[from] ?? from)
    if (!to) {
      setCollectTimesMutation({ status: 'error', message: 'Enter a time as HH:mm.' })
      return
    }
    setCollectTimesMutation({ status: 'running' })
    try {
      const body = await patchCollectTime(selectedTrackedRoute.id, from, to)
      applyCollectTimes(body)
      setCollectTimesMutation({
        status: 'success',
        message: `Changed ${from} to ${to} ${body.timezone}.`,
      })
    } catch (caught: unknown) {
      setCollectTimesMutation({ status: 'error', message: apiErrorMessage(caught) })
    }
  }

  async function runRemoveCollectTime(time: string) {
    if (
      !selectedTrackedRoute ||
      collectTimesState.status !== 'ready' ||
      collectTimesState.times.length <= 1
    ) {
      return
    }
    setCollectTimesMutation({ status: 'running' })
    try {
      const body = await deleteCollectTime(selectedTrackedRoute.id, time)
      applyCollectTimes(body)
      setCollectTimesMutation({ status: 'success', message: `Removed ${time} ${body.timezone}.` })
    } catch (caught: unknown) {
      setCollectTimesMutation({ status: 'error', message: apiErrorMessage(caught) })
    }
  }

  async function runIncomingImport() {
    if (!canImport) {
      return
    }
    setImportState({ status: 'running' })
    try {
      const data = await postIncomingImport()
      setImportState({ status: 'success', data })
    } catch (caught: unknown) {
      setImportState({ status: 'error', message: apiErrorMessage(caught) })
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
        <button
          type="button"
          role="tab"
          id="tab-records"
          aria-selected={tab === 'records'}
          aria-controls="panel-records"
          className={tab === 'records' ? 'tab active' : 'tab'}
          onClick={() => setTab('records')}
        >
          Registros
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
          <DateRangePicker
            idPrefix="Results"
            range={resultsRange}
            onChange={setResultsRange}
            disabled={loadState.status === 'loading'}
          />
          <div className="actions">
            <button type="submit" disabled={!canLoad || loadState.status === 'loading'}>
              {loadState.status === 'loading' ? 'Loading…' : 'Load history'}
            </button>
            {!canLoad && !isInvertedRange(resultsRange) ? (
              <p className="hint" data-testid="selection-hint">
                Enter origin, destination, and an inclusive departure window.
              </p>
            ) : null}
          </div>
        </form>

        {loadState.status === 'idle' ? (
          <StatusMessage kind="info" title="Ready when you are">
            Choose a route and a departure window, then load history from the Core API.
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
            <InsightsPanel cheapest={loadState.data.cheapest_departure} />
          </>
        ) : null}

        {loadState.status === 'ready' ? (
          <>
            <InsightsPanel cheapest={loadState.data.cheapest_departure} />
            <DepartureDateColors
              series={loadState.data.series}
              departureDates={loadState.data.departure_dates}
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
        <form
          className="controls"
          onSubmit={(event) => {
            event.preventDefault()
            void runCollect()
          }}
        >
          <RouteForm
            idPrefix="Control"
            origin={controlOrigin}
            destination={controlDestination}
            airports={airports}
            onOriginChange={setControlOrigin}
            onDestinationChange={setControlDestination}
            disabled={controlBusy}
          />
          <DateRangePicker
            idPrefix="Control"
            range={controlRange}
            onChange={setControlRange}
            disabled={controlBusy}
          />
          <p className="hint" data-testid="collection-window">
            {controlWindowReady
              ? `Collection window: ${formatDisplayDate(controlRange.start)} → ${formatDisplayDate(controlRange.end)}. This collection route is independent of the Results query.`
              : 'Set an inclusive departure window for collection. This collection route is independent of the Results query.'}
          </p>
          <div className="actions">
            <button type="submit" disabled={!canCollect}>
              {collectState.status === 'running' ? 'Collecting…' : 'Collect fares'}
            </button>
            {!controlRouteKnown ? (
              <p className="hint" data-testid="unknown-airport-hint">
                Choose origin and destination from the airport catalog.
              </p>
            ) : null}
          </div>
        </form>

        {collectState.status === 'running' ? (
          <StatusMessage kind="info" title="Collecting fares">
            Starting the scraper for {collectState.route.origin} → {collectState.route.destination} (
            {formatDisplayDate(collectState.route.from_date)} →{' '}
            {formatDisplayDate(collectState.route.to_date)}).
          </StatusMessage>
        ) : null}

        {collectState.status === 'success' ? (
          <StatusMessage kind="info" title="Collection finished">
            Imported {collectState.data.inserted_rows} new fare row(s) for {collectState.data.origin}{' '}
            → {collectState.data.destination} ({formatDisplayDate(collectState.data.from_date)} →{' '}
            {formatDisplayDate(collectState.data.to_date)}). Open Results, select that route and
            window, then load history.
          </StatusMessage>
        ) : null}

        {collectState.status === 'error' ? (
          <StatusMessage kind="error" title="Could not collect fares">
            {formatDatesInText(collectState.message)}
          </StatusMessage>
        ) : null}

        <div className="controls incoming-import">
          <p className="hint" data-testid="incoming-import-hint">
            Import every JSON snapshot currently in the Core incoming folder. Valid files move to
            processed, invalid files move to quarantine, and a second import of the same snapshot
            inserts no extra rows.
          </p>
          <div className="actions">
            <button
              type="button"
              data-testid="import-incoming"
              disabled={!canImport}
              onClick={() => {
                void runIncomingImport()
              }}
            >
              {importState.status === 'running' ? 'Importing…' : 'Import incoming snapshots'}
            </button>
          </div>
        </div>

        {importState.status === 'running' ? (
          <StatusMessage kind="info" title="Importing incoming snapshots">
            Core is importing JSON snapshot files from the incoming folder.
          </StatusMessage>
        ) : null}

        {importState.status === 'success' ? (
          <StatusMessage
            kind="info"
            title={
              importState.data.imported_files === 0 && importState.data.quarantined_files === 0
                ? 'Incoming folder is empty'
                : 'Import finished'
            }
          >
            Imported {importState.data.imported_files} snapshot file(s), inserted{' '}
            {importState.data.inserted_rows} new fare row(s), and quarantined{' '}
            {importState.data.quarantined_files} file(s).
          </StatusMessage>
        ) : null}

        {importState.status === 'error' ? (
          <StatusMessage kind="error" title="Could not import incoming snapshots">
            {importState.message}
          </StatusMessage>
        ) : null}

        <div className="controls tracked-routes">
          <p className="hint" data-testid="tracked-routes-hint">
            Register the Control route and departure window for tracking. A new tracking
            starts with 10:00 and 16:00 America/Sao_Paulo. Select a tracked route to see
            and edit its Collect times. Core Collects a tracked route only at that route’s
            saved times while serve is running. The stored window stays on those dates.
            Collect now runs that tracking immediately. Collect times and Collect runs stay
            collapsed until you open them. Delete tracking removes only that registration and
            stops future scheduled Collect. Collected fares stay on Registros. Control shows
            Collect runs only for trackings that are still registered.
          </p>
          <div className="actions">
            <button
              type="button"
              data-testid="register-tracked-route"
              disabled={!canRegister}
              onClick={() => {
                void runRegisterTrackedRoute()
              }}
            >
              {registerState.status === 'running' ? 'Registering…' : 'Register for tracking'}
            </button>
          </div>
        </div>

        {registerState.status === 'success' ? (
          <StatusMessage kind="info" title="Route registered for tracking">
            Tracking {formatRouteWindow(registerState.route)}.
          </StatusMessage>
        ) : null}

        {registerState.status === 'error' ? (
          <StatusMessage kind="error" title="Could not register tracked route">
            {registerState.message}
          </StatusMessage>
        ) : null}

        {trackedRoutesState.status === 'loading' ? (
          <StatusMessage kind="info" title="Loading tracked routes">
            Core is listing registered routes.
          </StatusMessage>
        ) : null}

        {trackedRoutesState.status === 'error' ? (
          <StatusMessage kind="error" title="Could not load tracked routes">
            {trackedRoutesState.message}
          </StatusMessage>
        ) : null}

        {trackedRoutesState.status === 'empty' ? (
          <StatusMessage kind="empty" title="No tracked routes yet">
            Register the Control route and window to track it. Collect fares and Import incoming
            snapshots stay available.
          </StatusMessage>
        ) : null}

        {deleteTrackingState.status === 'confirming' || deleteTrackingState.status === 'running' ? (
          <DeleteTrackingConfirm
            route={deleteTrackingState.route}
            busy={deleteTrackingState.status === 'running'}
            onCancel={cancelDeleteTracking}
            onConfirm={() => {
              void confirmDeleteTracking()
            }}
          />
        ) : null}

        {deleteTrackingState.status === 'success' ? (
          <StatusMessage kind="info" title="Tracking deleted">
            Removed tracking for {formatRouteWindow(deleteTrackingState.route)}. Collected fares
            stay on Registros.
          </StatusMessage>
        ) : null}

        {deleteTrackingState.status === 'error' ? (
          <StatusMessage kind="error" title="Could not delete tracking">
            {deleteTrackingState.message}
          </StatusMessage>
        ) : null}

        {trackedRoutesState.status === 'ready' ? (
          <section className="collections-panel" data-testid="tracked-routes-list">
            <h2>Tracked routes</h2>
            <ul className="tracked-route-list">
              {trackedRoutesState.routes.map((route) => (
                <li key={route.id} className="tracked-route-row">
                  <button
                    type="button"
                    className={
                      selectedTrackedRoute?.id === route.id
                        ? 'tracked-route selected'
                        : 'tracked-route'
                    }
                    aria-pressed={selectedTrackedRoute?.id === route.id}
                    onClick={() => selectTrackedRoute(route)}
                  >
                    {formatRouteWindow(route)}
                  </button>
                  <button
                    type="button"
                    data-testid={`collect-now-${route.id}`}
                    disabled={controlBusy || deleteTrackingState.status === 'confirming'}
                    onClick={() => {
                      void runTrackedCollect(route)
                    }}
                  >
                    {collectState.status === 'running' &&
                    collectState.route.origin === route.origin &&
                    collectState.route.destination === route.destination &&
                    collectState.route.from_date === route.from_date &&
                    collectState.route.to_date === route.to_date
                      ? 'Collecting…'
                      : 'Collect now'}
                  </button>
                  <button
                    type="button"
                    className="danger"
                    data-testid={`delete-tracking-${route.id}`}
                    disabled={controlBusy || deleteTrackingState.status === 'confirming'}
                    onClick={() => requestDeleteTracking(route)}
                  >
                    Delete tracking
                  </button>
                </li>
              ))}
            </ul>
          </section>
        ) : null}

        {selectedTrackedRoute ? (
          <div className="controls collect-times">
            <button
              type="button"
              data-testid="toggle-collect-times"
              aria-expanded={collectTimesOpen}
              onClick={() => setCollectTimesOpen((open) => !open)}
            >
              {collectTimesOpen ? 'Hide Collect times' : 'Collect times'}
            </button>
            {collectTimesOpen ? (
              <>
            <p className="hint" data-testid="collect-times-hint">
              Collect times for {formatRouteWindow(selectedTrackedRoute)} use HH:mm in
              America/Sao_Paulo. Add a time, edit an existing time, or remove one. At least one
              time stays. A duplicate time on this tracking is rejected.
            </p>
            {collectTimesState.status === 'loading' ? (
              <StatusMessage kind="info" title="Loading Collect times">
                Core is listing Collect times for this tracking.
              </StatusMessage>
            ) : null}
            {collectTimesState.status === 'error' ? (
              <StatusMessage kind="error" title="Could not load Collect times">
                {collectTimesState.message}
              </StatusMessage>
            ) : null}
            {collectTimesState.status === 'ready' ? (
              <section className="collections-panel" data-testid="collect-times-list">
                <h2>Collect times ({collectTimesState.timezone})</h2>
                <ul className="collect-time-list">
                  {collectTimesState.times.map((time) => (
                    <li key={time} className="collect-time-row">
                      <label>
                        Collect time
                        <input
                          type="time"
                          data-testid={`collect-time-${time}`}
                          value={collectTimeEdits[time] ?? time}
                          onChange={(event) =>
                            setCollectTimeEdits((current) => ({
                              ...current,
                              [time]: event.target.value,
                            }))
                          }
                        />
                      </label>
                      <button
                        type="button"
                        data-testid={`save-collect-time-${time}`}
                        disabled={controlBusy}
                        onClick={() => {
                          void runEditCollectTime(time)
                        }}
                      >
                        Save
                      </button>
                      <button
                        type="button"
                        className="danger"
                        data-testid={`remove-collect-time-${time}`}
                        disabled={controlBusy || collectTimesState.times.length <= 1}
                        onClick={() => {
                          void runRemoveCollectTime(time)
                        }}
                      >
                        Remove
                      </button>
                    </li>
                  ))}
                </ul>
                <div className="collect-time-add">
                  <label>
                    Add Collect time
                    <input
                      type="time"
                      data-testid="collect-time-input"
                      value={newCollectTime}
                      onChange={(event) => setNewCollectTime(event.target.value)}
                    />
                  </label>
                  <button
                    type="button"
                    data-testid="add-collect-time"
                    disabled={controlBusy || newCollectTime.trim().length === 0}
                    onClick={() => {
                      void runAddCollectTime()
                    }}
                  >
                    {collectTimesMutation.status === 'running' ? 'Saving…' : 'Add time'}
                  </button>
                </div>
              </section>
            ) : null}
            {collectTimesMutation.status === 'success' ? (
              <StatusMessage kind="info" title="Collect times updated">
                {collectTimesMutation.message}
              </StatusMessage>
            ) : null}
            {collectTimesMutation.status === 'error' ? (
              <StatusMessage kind="error" title="Could not update Collect times">
                {collectTimesMutation.message}
              </StatusMessage>
            ) : null}
              </>
            ) : null}
            <button
              type="button"
              data-testid="toggle-collect-runs"
              aria-expanded={collectRunsOpen}
              onClick={() => setCollectRunsOpen((open) => !open)}
            >
              {collectRunsOpen ? 'Hide Collect runs' : 'Collect runs'}
            </button>
            {collectRunsOpen ? (
              <>
        {collectRunsState.status === 'loading' ? (
          <StatusMessage kind="info" title="Loading Collect runs">
            Core is listing Collect runs for {formatRouteWindow(collectRunsState.route)}.
          </StatusMessage>
        ) : null}

        {collectRunsState.status === 'error' ? (
          <StatusMessage kind="error" title="Could not load Collect runs">
            {collectRunsState.message}
          </StatusMessage>
        ) : null}

        {collectRunsState.status === 'empty' ? (
          <StatusMessage kind="empty" title="No Collect runs for this route">
            Manual Collect fares and scheduled Collects for {formatRouteWindow(collectRunsState.route)}{' '}
            will appear here, including failures. Incoming-folder imports stay out of this list.
          </StatusMessage>
        ) : null}

        {collectRunsState.status === 'ready' ? (
          <section className="collections-panel" data-testid="collect-runs-list">
            <h2>Collect runs for {formatRouteWindow(collectRunsState.route)}</h2>
            <table className="collections-table">
              <thead>
                <tr>
                  <th>Started</th>
                  <th>Trigger</th>
                  <th>Status</th>
                  <th>Collected at</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {collectRunsState.runs.map((run) => (
                  <tr key={run.id}>
                    <td>{formatDisplayTimestamp(run.started_at)}</td>
                    <td>{run.trigger}</td>
                    <td>{run.status}</td>
                    <td>{run.collected_at ? formatDisplayTimestamp(run.collected_at) : '—'}</td>
                    <td>
                      <button
                        type="button"
                        onClick={() =>
                          setOpenedRunId((current) => (current === run.id ? null : run.id))
                        }
                      >
                        {openedRunId === run.id ? 'Hide log' : 'Show log'}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            {openedRunId != null
              ? collectRunsState.runs
                  .filter((run) => run.id === openedRunId)
                  .map((run) => (
                    <div key={run.id} className="scraper-log" data-testid="scraper-log">
                      <h3>Scraper log</h3>
                      {run.error ? <p className="hint">{formatDatesInText(run.error)}</p> : null}
                      <pre>
                        {run.scraper_log.trim()
                          ? formatDatesInText(run.scraper_log)
                          : 'No scraper log for this run.'}
                      </pre>
                    </div>
                  ))
              : null}
          </section>
        ) : null}
              </>
            ) : null}
          </div>
        ) : null}
      </div>

      <div
        role="tabpanel"
        id="panel-records"
        aria-labelledby="tab-records"
        hidden={tab !== 'records'}
      >
        <div className="controls">
          <RouteForm
            idPrefix="Registros"
            origin={recordsOrigin}
            destination={recordsDestination}
            airports={airports}
            onOriginChange={setRecordsOrigin}
            onDestinationChange={setRecordsDestination}
            disabled={recordsState.status === 'loading'}
          />
          <p className="hint" data-testid="records-filter-hint">
            {recordsFilterEmpty
              ? 'Showing every stored collection. Choose origin and destination to filter by route. This filter is independent of Results and Control.'
              : recordsFilterPartial
                ? 'Choose both origin and destination to filter by route, or clear the filter to list every collection.'
                : `Filtering collections for ${recordsOrigin.trim().toUpperCase()} → ${recordsDestination.trim().toUpperCase()}. This filter is independent of Results and Control.`}
          </p>
          <div className="actions">
            <button
              type="button"
              data-testid="clear-records-filter"
              onClick={clearRecordsFilter}
              disabled={recordsFilterEmpty || recordsState.status === 'loading'}
            >
              Clear filter
            </button>
          </div>
        </div>

        {clearState.status === 'confirming' || clearState.status === 'running' ? (
          <ClearConfirm
            slice={clearState.slice}
            busy={clearState.status === 'running'}
            onCancel={cancelClear}
            onConfirm={() => {
              void confirmClear()
            }}
          />
        ) : null}

        {clearState.status === 'success' ? (
          <StatusMessage kind="info" title="Fare prices cleared">
            Removed {clearState.deletedRows} stored fare row(s). Snapshot files were left in
            place. The airport catalog is unchanged.
          </StatusMessage>
        ) : null}

        {clearState.status === 'error' ? (
          <StatusMessage kind="error" title="Could not clear fare prices">
            {clearState.message}
          </StatusMessage>
        ) : null}

        {recordsFilterPartial ? (
          <StatusMessage kind="info" title="Route filter incomplete">
            Select both origin and destination from the airport catalog, or clear the filter.
          </StatusMessage>
        ) : null}

        {recordsState.status === 'loading' && !recordsFilterPartial ? (
          <StatusMessage kind="info" title="Loading collections">
            Reading stored fare collections from the Core API.
          </StatusMessage>
        ) : null}

        {recordsState.status === 'error' ? (
          <StatusMessage kind="error" title="Could not load collections">
            {recordsState.message}
          </StatusMessage>
        ) : null}

        {recordsState.status === 'empty' && !recordsFilterPartial ? (
          <StatusMessage kind="empty" title="No stored collections">
            {recordsFilterComplete
              ? `The Core API returned no collections for ${recordsOrigin.trim().toUpperCase()} → ${recordsDestination.trim().toUpperCase()}.`
              : 'The Core API returned no stored fare collections. Collect or import snapshots, then open this tab again.'}
          </StatusMessage>
        ) : null}

        {recordsState.status === 'ready' && !recordsFilterPartial ? (
          <CollectionsTable
            collections={recordsState.collections}
            openKey={
              rowsState.status === 'idle' ? null : collectionKey(rowsState.collection)
            }
            onOpen={(collection) => {
              void openCollection(collection)
            }}
            onClose={closeCollection}
            onClear={(collection) => {
              requestClear({
                kind: 'collection',
                origin: collection.origin,
                destination: collection.destination,
                collectedAt: collection.collected_at,
                source: collection.source,
                tripType: collection.trip_type,
              })
            }}
            clearDisabled={clearState.status === 'running' || clearState.status === 'confirming'}
          />
        ) : null}

        <div className="actions records-clear-actions">
          <button
            type="button"
            className="danger"
            data-testid="clear-this-route"
            disabled={
              !recordsFilterComplete ||
              recordsFilterPartial ||
              clearState.status === 'running' ||
              clearState.status === 'confirming'
            }
            onClick={() => {
              requestClear({
                kind: 'route',
                origin: recordsOrigin.trim().toUpperCase(),
                destination: recordsDestination.trim().toUpperCase(),
              })
            }}
          >
            Clear this route
          </button>
          <button
            type="button"
            className="danger"
            data-testid="clear-all-fares"
            disabled={clearState.status === 'running' || clearState.status === 'confirming'}
            onClick={() => {
              requestClear({ kind: 'all' })
            }}
          >
            Clear all fare prices
          </button>
        </div>

        {rowsState.status === 'loading' ? (
          <StatusMessage kind="info" title="Loading collection rows">
            Reading stored prices for {rowsState.collection.origin} →{' '}
            {rowsState.collection.destination} at{' '}
            {formatDisplayTimestamp(rowsState.collection.collected_at)}.
          </StatusMessage>
        ) : null}

        {rowsState.status === 'error' ? (
          <StatusMessage kind="error" title="Could not load collection rows">
            {rowsState.message}
          </StatusMessage>
        ) : null}

        {rowsState.status === 'empty' ? (
          <StatusMessage kind="empty" title="No rows for this collection">
            This collection is no longer stored, or Core returned no prices for{' '}
            {rowsState.collection.origin} → {rowsState.collection.destination} at{' '}
            {formatDisplayTimestamp(rowsState.collection.collected_at)}.
          </StatusMessage>
        ) : null}

        {rowsState.status === 'ready' ? (
          <CollectionRowsTable
            origin={rowsState.collection.origin}
            destination={rowsState.collection.destination}
            collectedAt={rowsState.collection.collected_at}
            rows={rowsState.rows}
          />
        ) : null}
      </div>
    </div>
  )
}

export default App
