import { expect, test, type Page } from '@playwright/test'
import {
  defaultCollectTimes,
  emptyCollections,
  emptyCollectRuns,
  emptyHistory,
  emptyIncomingImport,
  emptyTrackedRoutes,
  mixedColorDepartures,
  mixedColorHistory,
  paginatedDepartures,
  paginatedHistory,
  rankedDepartures,
  rankedHistory,
  sampleAirports,
  sampleCollect,
  sampleCollectRuns,
  sampleIncomingImport,
  sampleCollections,
  sampleDepartures,
  sampleHistory,
  sampleOpoGruRows,
  samplePoaLisCollections,
  samplePoaLisRows,
  emptyPoaLisRows,
  sampleTrackedRoute,
  sampleTrackedRoutes,
} from './fixtures'

async function mockAirports(page: Page, body: unknown = sampleAirports, status = 200) {
  await page.route('**/api/v1/airports**', async (route) => {
    await route.fulfill({
      status,
      contentType: 'application/json',
      body: JSON.stringify(body),
    })
  })
}

async function mockDepartures(page: Page, body: unknown = sampleDepartures, status = 200) {
  await page.route('**/api/v1/fares/departures**', async (route) => {
    await route.fulfill({
      status,
      contentType: 'application/json',
      body: JSON.stringify(body),
    })
  })
}

async function mockImport(
  page: Page,
  body: unknown = sampleIncomingImport,
  status = 200,
  delayMs = 0,
) {
  await page.route('**/api/v1/import**', async (route) => {
    if (delayMs > 0) {
      await new Promise((resolve) => setTimeout(resolve, delayMs))
    }
    await route.fulfill({
      status,
      contentType: 'application/json',
      body: JSON.stringify(body),
    })
  })
}

async function mockCollectTimes(
  page: Page,
  body: unknown = defaultCollectTimes,
  status = 200,
) {
  await page.route('**/api/v1/collect-times**', async (route) => {
    if (route.request().method() === 'GET') {
      const url = new URL(route.request().url())
      const trackedRouteId = Number(url.searchParams.get('tracked_route_id') ?? '1')
      const payload =
        body && typeof body === 'object' && 'times' in (body as object)
          ? { ...(body as object), tracked_route_id: trackedRouteId }
          : body
      await route.fulfill({
        status,
        contentType: 'application/json',
        body: JSON.stringify(payload),
      })
      return
    }
    await route.fallback()
  })
}

async function mockTrackedRoutes(
  page: Page,
  body: unknown = emptyTrackedRoutes,
  status = 200,
) {
  await page.route('**/api/v1/tracked-routes**', async (route) => {
    if (route.request().method() === 'GET') {
      await route.fulfill({
        status,
        contentType: 'application/json',
        body: JSON.stringify(body),
      })
      return
    }
    await route.fallback()
  })
}

async function mockCollectRuns(
  page: Page,
  body: unknown = emptyCollectRuns,
  status = 200,
) {
  await page.route('**/api/v1/collect-runs**', async (route) => {
    await route.fulfill({
      status,
      contentType: 'application/json',
      body: JSON.stringify(body),
    })
  })
}

async function mockCollect(
  page: Page,
  body: unknown = sampleCollect,
  status = 200,
  delayMs = 0,
) {
  await page.route((url) => url.pathname === '/api/v1/collect', async (route) => {
    if (delayMs > 0) {
      await new Promise((resolve) => setTimeout(resolve, delayMs))
    }
    await route.fulfill({
      status,
      contentType: 'application/json',
      body: JSON.stringify(body),
    })
  })
}

async function mockHistory(page: Page, body: unknown, status = 200) {
  await page.route('**/api/v1/fares/history**', async (route) => {
    await route.fulfill({
      status,
      contentType: 'application/json',
      body: JSON.stringify(body),
    })
  })
}

async function mockCollections(
  page: Page,
  resolveBody: (url: URL) => unknown = () => sampleCollections,
  status = 200,
) {
  await page.route('**/api/v1/collections**', async (route) => {
    const url = new URL(route.request().url())
    if (url.pathname.endsWith('/rows')) {
      await route.fallback()
      return
    }
    if (route.request().method() !== 'GET') {
      await route.fallback()
      return
    }
    await route.fulfill({
      status,
      contentType: 'application/json',
      body: JSON.stringify(resolveBody(url)),
    })
  })
}

async function mockCollectionRows(
  page: Page,
  resolveBody: (url: URL) => unknown,
  status = 200,
) {
  await page.route('**/api/v1/collections/rows**', async (route) => {
    if (route.request().method() !== 'GET') {
      await route.fallback()
      return
    }
    const url = new URL(route.request().url())
    await route.fulfill({
      status,
      contentType: 'application/json',
      body: JSON.stringify(resolveBody(url)),
    })
  })
}

async function mockDeletes(
  page: Page,
  onDelete: (request: { method: string; url: URL }) => { status?: number; body: unknown },
) {
  const fulfillDelete = async (route: Parameters<Parameters<Page['route']>[1]>[0]) => {
    if (route.request().method() !== 'DELETE') {
      await route.fallback()
      return
    }
    const url = new URL(route.request().url())
    const result = onDelete({ method: 'DELETE', url })
    await route.fulfill({
      status: result.status ?? 200,
      contentType: 'application/json',
      body: JSON.stringify(result.body),
    })
  }
  await page.route('**/api/v1/collections**', fulfillDelete)
  await page.route((url) => url.pathname === '/api/v1/fares', fulfillDelete)
}

async function chooseAirport(page: Page, fieldLabel: string, query: string, optionName: string) {
  const input = page.getByLabel(fieldLabel)
  await input.click()
  await input.fill(query)
  await page.getByRole('option', { name: optionName }).click()
  await expect(input).toHaveValue(optionName)
}

test.describe('Fare Watcher dashboard (M5 + C3 + C4 + C6)', () => {
  test.beforeEach(async ({ page }) => {
    await mockAirports(page)
    await mockDepartures(page)
    await mockTrackedRoutes(page)
    await mockCollectRuns(page)
    await mockCollectTimes(page)
  })

  test('C3 tabs and independent catalog typeahead', async ({ page }) => {
    await page.goto('/')
    await expect(page.getByRole('tab', { name: 'Results' })).toBeVisible()
    await expect(page.getByRole('tab', { name: 'Control' })).toBeVisible()

    await chooseAirport(page, 'Results origin airport', 'porto alegre', 'POA — Porto Alegre')
    await chooseAirport(page, 'Results destination airport', 'Lisbon', 'LIS — Lisbon')

    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByLabel('Control origin airport')).toBeVisible()
    await chooseAirport(page, 'Control origin airport', 'OPO', 'OPO — Porto')
    await chooseAirport(page, 'Control destination airport', 'gru', 'GRU — Sao Paulo')

    await page.getByRole('tab', { name: 'Results' }).click()
    await expect(page.getByLabel('Results origin airport')).toHaveValue('POA — Porto Alegre')
    await expect(page.getByLabel('Results destination airport')).toHaveValue('LIS — Lisbon')

    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByLabel('Control origin airport')).toHaveValue('OPO — Porto')
    await expect(page.getByLabel('Control destination airport')).toHaveValue('GRU — Sao Paulo')
  })

  test('C4 inclusive range picker on both tabs', async ({ page }) => {
    await page.goto('/')
    await expect(page.getByLabel('Results departure window start')).toHaveAttribute('type', 'date')
    await expect(page.getByLabel('Results departure window end')).toHaveAttribute('type', 'date')
    await expect(page.getByLabel('Results departure window start')).toHaveValue('2027-08-01')
    await expect(page.getByLabel('Results departure window end')).toHaveValue('2027-10-31')
    await expect(page.getByRole('button', { name: 'Load history' })).toBeEnabled()

    await page.getByLabel('Results departure window start').fill('2027-11-01')
    await expect(page.getByTestId('results-range-error')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Load history' })).toBeDisabled()

    await page.getByLabel('Results departure window start').fill('2027-08-01')
    await expect(page.getByTestId('results-range-error')).toHaveCount(0)
    await expect(page.getByRole('button', { name: 'Load history' })).toBeEnabled()

    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByLabel('Control departure window start')).toHaveAttribute('type', 'date')
    await expect(page.getByLabel('Control departure window end')).toHaveAttribute('type', 'date')
    await expect(page.getByLabel('Control departure window start')).toHaveValue('2027-08-01')
    await expect(page.getByLabel('Control departure window end')).toHaveValue('2027-10-31')
    await page.getByLabel('Control departure window start').fill('2027-10-01')
    await page.getByLabel('Control departure window end').fill('2027-10-31')
    await expect(page.getByTestId('collection-window')).toContainText('01/10/2027 → 31/10/2027')

    await page.getByLabel('Control departure window start').fill('2027-11-01')
    await expect(page.getByTestId('control-range-error')).toBeVisible()
    await expect(page.getByTestId('collection-window')).toContainText(
      'Set an inclusive departure window for collection',
    )

    await page.getByRole('tab', { name: 'Results' }).click()
    await expect(page.getByLabel('Results departure window start')).toHaveValue('2027-08-01')
    await expect(page.getByLabel('Results departure window end')).toHaveValue('2027-10-31')
  })

  test('C4 chosen date selectors send ISO dates on load and collect', async ({ page }) => {
    const historyUrls: string[] = []
    const collectBodies: unknown[] = []
    await page.route('**/api/v1/fares/departures**', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          origin: 'POA',
          destination: 'LIS',
          departure_dates: ['2027-09-10', '2027-09-12', '2027-09-17'],
        }),
      })
    })
    await page.route('**/api/v1/fares/history**', async (route) => {
      historyUrls.push(route.request().url())
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          origin: 'POA',
          destination: 'LIS',
          departure_dates: ['2027-09-10', '2027-09-12'],
          series: [],
          cheapest_departure: null,
          best_buy_moments: [],
        }),
      })
    })
    await page.route((url) => url.pathname === '/api/v1/collect', async (route) => {
      collectBodies.push(route.request().postDataJSON())
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          origin: 'POA',
          destination: 'LIS',
          from_date: '2027-09-10',
          to_date: '2027-09-12',
          inserted_rows: 0,
        }),
      })
    })

    await page.goto('/')
    await page.getByLabel('Results departure window start').fill('2027-09-10')
    await page.getByLabel('Results departure window end').fill('2027-09-12')
    await page.getByRole('button', { name: 'Load history' }).click()
    await expect(page.getByTestId('status-empty')).toBeVisible()
    expect(historyUrls).toHaveLength(1)
    expect(historyUrls[0]).toContain('departure_date=2027-09-10')
    expect(historyUrls[0]).toContain('departure_date=2027-09-12')
    expect(historyUrls[0]).not.toContain('departure_date=2027-09-17')

    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByLabel('Control departure window start').fill('2027-09-10')
    await page.getByLabel('Control departure window end').fill('2027-09-12')
    await expect(page.getByTestId('collection-window')).toContainText('10/09/2027 → 12/09/2027')
    await page.getByRole('button', { name: 'Collect fares' }).click()
    await expect(page.getByText('Collection finished')).toBeVisible()
    expect(collectBodies).toEqual([
      {
        origin: 'POA',
        destination: 'LIS',
        from_date: '2027-09-10',
        to_date: '2027-09-12',
      },
    ])
  })

  test('C4 results load uses stored dates inside the window', async ({ page }) => {
    const historyUrls: string[] = []
    await page.route('**/api/v1/fares/history**', async (route) => {
      historyUrls.push(route.request().url())
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(sampleHistory),
      })
    })
    await page.goto('/')
    await page.getByLabel('Results departure window start').fill('2027-09-10')
    await page.getByLabel('Results departure window end').fill('2027-09-17')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('fare-chart')).toBeVisible()
    expect(historyUrls).toHaveLength(1)
    expect(historyUrls[0]).toContain('departure_date=2027-09-10')
    expect(historyUrls[0]).toContain('departure_date=2027-09-17')
    expect(historyUrls[0]).not.toContain('departure_date=2027-10-01')
  })

  test('M5.2–M5.3 chart and highlights from mocked API', async ({ page }) => {
    await mockHistory(page, sampleHistory)
    await page.goto('/')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('fare-chart')).toBeVisible()
    await expect(page.getByTestId('cheapest-departure')).toContainText('17/09/2027')
    await expect(page.getByTestId('departure-date-2027-09-17')).toContainText('17/09/2027')
    await expect(page.getByTestId('cheapest-departure')).toContainText('795')
    await expect(page.getByTestId('best-buy-moments')).toHaveCount(0)
    await expect(page.getByText('Best buy moment')).toHaveCount(0)
    await expect(page.getByTestId('departure-date-2027-09-17')).toHaveAttribute('data-rank', 'blue')
    await expect(page.getByTestId('departure-date-2027-09-10')).toHaveAttribute('data-rank', 'green')
    await expect(page.getByTestId('departure-calendar-month')).toHaveText('September 2027')
    await expect(page.getByTestId('departure-calendar-prev')).toBeDisabled()
    await expect(page.getByTestId('departure-calendar-next')).toBeDisabled()
    await expect(page.locator('.departure-date-list')).toHaveCount(0)

    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('tab', { name: 'Results' }).click()
    await expect(page.getByTestId('fare-chart')).toBeVisible()
    await expect(page.getByTestId('departure-date-colors')).toBeVisible()
  })

  test('Results colors departure dates from loaded history', async ({ page }) => {
    await mockDepartures(page, rankedDepartures)
    await mockHistory(page, rankedHistory)
    await page.goto('/')
    await page.getByLabel('Results departure window start').fill('2027-09-01')
    await page.getByLabel('Results departure window end').fill('2027-09-07')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('fare-chart')).toBeVisible()
    await expect(page.getByTestId('best-buy-moments')).toHaveCount(0)
    await expect(page.getByTestId('departure-date-2027-09-06')).toHaveAttribute('data-rank', 'blue')
    await expect(page.getByTestId('departure-date-2027-09-02')).toHaveAttribute('data-rank', 'green')
    await expect(page.getByTestId('departure-date-2027-09-01')).toHaveAttribute('data-rank', 'green')
    await expect(page.getByTestId('departure-date-2027-09-03')).toHaveAttribute('data-rank', 'none')
    await expect(page.getByTestId('departure-date-2027-09-07')).toHaveAttribute('data-rank', 'red')
    await expect(page.getByTestId('departure-date-2027-09-05')).toHaveAttribute('data-rank', 'red')
    await expect(page.getByTestId('departure-date-2027-09-04')).toHaveAttribute('data-rank', 'red')
    await expect(page.getByTestId('calendar-day-2027-09-08')).toBeVisible()
    await expect(page.getByTestId('calendar-day-2027-09-08')).not.toHaveClass(/rank-/)
  })

  test('Results calendar pages between loaded departure months', async ({ page }) => {
    await mockDepartures(page, paginatedDepartures)
    await mockHistory(page, paginatedHistory)
    await page.goto('/')
    await page.getByLabel('Results departure window start').fill('2027-09-01')
    await page.getByLabel('Results departure window end').fill('2027-10-01')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('departure-calendar-month')).toHaveText('September 2027')
    await expect(page.getByTestId('departure-date-2027-09-17')).toHaveAttribute('data-rank', 'blue')
    await expect(page.getByTestId('departure-date-2027-10-01')).toHaveCount(0)
    await expect(page.getByTestId('departure-calendar-prev')).toBeDisabled()
    await expect(page.getByTestId('departure-calendar-next')).toBeEnabled()

    await page.getByTestId('departure-calendar-next').click()
    await expect(page.getByTestId('departure-calendar-month')).toHaveText('October 2027')
    await expect(page.getByTestId('departure-date-2027-10-01')).toHaveAttribute('data-rank', 'green')
    await expect(page.getByTestId('departure-date-2027-09-17')).toHaveCount(0)
    await expect(page.getByTestId('departure-calendar-next')).toBeDisabled()

    await page.getByTestId('departure-calendar-prev').click()
    await expect(page.getByTestId('departure-calendar-month')).toHaveText('September 2027')
    await expect(page.getByTestId('departure-date-2027-09-17')).toHaveAttribute('data-rank', 'blue')
  })

  test('Results and Control still accept a window longer than two months', async ({ page }) => {
    await page.goto('/')
    await page.getByLabel('Results departure window start').fill('2027-09-01')
    await page.getByLabel('Results departure window end').fill('2027-12-01')
    await expect(page.getByRole('button', { name: 'Load history' })).toBeEnabled()
    await expect(page.getByTestId('results-range-error')).toHaveCount(0)

    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByLabel('Control departure window start').fill('2027-09-01')
    await page.getByLabel('Control departure window end').fill('2027-12-01')
    await expect(page.getByTestId('collection-window')).toContainText('01/09/2027 → 01/12/2027')
    await expect(page.getByRole('button', { name: 'Collect fares' })).toBeEnabled()
    await expect(page.getByTestId('control-range-error')).toHaveCount(0)
  })

  test('Results chart paints criteria lines and leaves other dates light gray', async ({ page }) => {
    await mockDepartures(page, mixedColorDepartures)
    await mockHistory(page, mixedColorHistory)
    await page.goto('/')
    await page.getByLabel('Results departure window start').fill('2027-09-01')
    await page.getByLabel('Results departure window end').fill('2027-09-11')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('fare-chart')).toBeVisible()
    await expect(page.getByTestId('departure-date-2027-09-01')).toHaveAttribute('data-rank', 'blue')
    await expect(page.getByTestId('departure-date-2027-09-04')).toHaveAttribute('data-rank', 'green')
    await expect(page.getByTestId('departure-date-2027-09-06')).toHaveAttribute('data-rank', 'none')
    await expect(page.getByTestId('departure-date-2027-09-07')).toHaveAttribute('data-rank', 'red')

    const strokes = await page.locator('[data-testid="fare-chart"] .recharts-line-curve').evaluateAll(
      (nodes) =>
        nodes.map((node) => ({
          name: node.closest('.recharts-line')?.getAttribute('name') ?? node.getAttribute('name'),
          stroke: node.getAttribute('stroke'),
        })),
    )
    expect(strokes).toEqual(
      expect.arrayContaining([
        { name: '01/09/2027', stroke: '#1d4ed8' },
        { name: '04/09/2027', stroke: '#15803d' },
        { name: '06/09/2027', stroke: '#d0d0d0' },
        { name: '07/09/2027', stroke: '#be123c' },
      ]),
    )

    const paintOrder = await page
      .locator('[data-testid="fare-chart"] .recharts-line-curve')
      .evaluateAll((nodes) =>
        nodes.map((node) => ({
          name: node.closest('.recharts-line')?.getAttribute('name') ?? node.getAttribute('name'),
          stroke: node.getAttribute('stroke'),
        })),
      )
    const leftover = paintOrder.filter((line) => line.stroke === '#d0d0d0')
    const criteria = paintOrder.filter((line) => line.stroke !== '#d0d0d0')
    expect(leftover.length).toBeGreaterThan(0)
    expect(criteria.length).toBeGreaterThan(0)
    expect(paintOrder.slice(0, leftover.length)).toEqual(leftover)
    expect(paintOrder.slice(leftover.length)).toEqual(criteria)

    const leftoverDots = page.locator(
      '[data-testid="fare-chart"] .recharts-line-dots .recharts-line-dot[stroke="#d0d0d0"]',
    )
    await expect(leftoverDots).toHaveCount(0)
    await expect(
      page.locator('[data-testid="fare-chart"] .recharts-line-dots .recharts-line-dot[stroke="#1d4ed8"]'),
    ).not.toHaveCount(0)
    await expect(page.locator('[data-testid="fare-chart"] .recharts-legend-wrapper')).toHaveCount(0)
    await expect(page.getByTestId('toggle-leftover-lines')).toBeChecked()
  })

  test('Results can hide and show leftover gray chart lines', async ({ page }) => {
    await mockDepartures(page, mixedColorDepartures)
    await mockHistory(page, mixedColorHistory)
    await page.goto('/')
    await page.getByLabel('Results departure window start').fill('2027-09-01')
    await page.getByLabel('Results departure window end').fill('2027-09-11')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('fare-chart')).toBeVisible()
    await expect(page.locator('[data-testid="fare-chart"] .recharts-legend-wrapper')).toHaveCount(0)

    const leftoverStrokes = page.locator(
      '[data-testid="fare-chart"] .recharts-line-curve[stroke="#d0d0d0"]',
    )
    const criteriaStrokes = page.locator(
      '[data-testid="fare-chart"] .recharts-line-curve:not([stroke="#d0d0d0"])',
    )
    await expect(leftoverStrokes).not.toHaveCount(0)
    const criteriaCount = await criteriaStrokes.count()
    expect(criteriaCount).toBeGreaterThan(0)

    await page.getByTestId('toggle-leftover-lines').uncheck()
    await expect(page.getByTestId('toggle-leftover-lines')).not.toBeChecked()
    await expect(leftoverStrokes).toHaveCount(0)
    await expect(criteriaStrokes).toHaveCount(criteriaCount)
    await expect(page.getByTestId('departure-date-2027-09-01')).toHaveAttribute('data-rank', 'blue')
    await expect(page.getByTestId('departure-calendar-month')).toHaveText('September 2027')

    await page.getByTestId('toggle-leftover-lines').check()
    await expect(page.getByTestId('toggle-leftover-lines')).toBeChecked()
    await expect(leftoverStrokes).not.toHaveCount(0)
    await expect(criteriaStrokes).toHaveCount(criteriaCount)
  })

  test('M5.4 empty state when no stored dates fall in the window', async ({ page }) => {
    await mockDepartures(page, { origin: 'POA', destination: 'LIS', departure_dates: [] })
    await page.goto('/')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('status-empty')).toBeVisible()
    await expect(page.getByTestId('status-empty')).toContainText('No fare history')
    await expect(page.getByTestId('fare-chart')).toHaveCount(0)
  })

  test('M5.4 empty state when API returns no series', async ({ page }) => {
    await mockHistory(page, emptyHistory)
    await page.goto('/')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('status-empty')).toBeVisible()
    await expect(page.getByTestId('status-empty')).toContainText('No fare history')
    await expect(page.getByTestId('fare-chart')).toHaveCount(0)
  })

  test('M5.4 API error state', async ({ page }) => {
    await mockHistory(page, { error: 'database error' }, 500)
    await page.goto('/')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('status-error')).toBeVisible()
    await expect(page.getByTestId('status-error')).toContainText('API error (500)')
    await expect(page.getByTestId('status-error')).toContainText('database error')
  })

  test('M5.4 network / unreachable API', async ({ page }) => {
    await page.route('**/api/v1/fares/departures**', async (route) => {
      await route.abort('connectionfailed')
    })
    await page.goto('/')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('status-error')).toBeVisible()
    await expect(page.getByTestId('status-error')).toContainText('Could not reach the Core API')
  })

  test('C6 collect shows progress then success and Results can load history', async ({ page }) => {
    await mockCollect(page, sampleCollect, 200, 400)
    await mockHistory(page, sampleHistory)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByRole('button', { name: 'Collect fares' })).toBeEnabled()

    await page.getByRole('button', { name: 'Collect fares' }).click()
    await expect(page.getByRole('button', { name: 'Collecting…' })).toBeDisabled()
    await expect(page.getByText('Collecting fares')).toBeVisible()

    await expect(page.getByText('Collection finished')).toBeVisible()
    await expect(page.getByText('Imported 2 new fare row(s)')).toBeVisible()

    await page.getByRole('tab', { name: 'Results' }).click()
    await chooseAirport(page, 'Results origin airport', 'POA', 'POA — Porto Alegre')
    await chooseAirport(page, 'Results destination airport', 'LIS', 'LIS — Lisbon')
    await page.getByLabel('Results departure window start').fill('2027-09-10')
    await page.getByLabel('Results departure window end').fill('2027-09-17')
    await page.getByRole('button', { name: 'Load history' }).click()
    await expect(page.getByTestId('fare-chart')).toBeVisible()
  })

  test('C6 collect failure is shown on the Control tab', async ({ page }) => {
    await mockCollect(page, { error: 'Scraper path not found: /missing/cli.js' }, 503)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('button', { name: 'Collect fares' }).click()

    await expect(page.getByText('Could not collect fares')).toBeVisible()
    await expect(page.getByTestId('status-error')).toContainText('API error (503)')
    await expect(page.getByTestId('status-error')).toContainText('Scraper path not found')
  })

  test('C6 collect failure shows the last scraper log lines', async ({ page }) => {
    await mockCollect(
      page,
      {
        error:
          'Scraper process failed (exit 1): Scrape failed: Date calendar prices did not load\nLast scraper log:\nPOA-LIS 2027-09-10 2027-09-17 opened the page\nPOA-LIS 2027-09-10 2027-09-17 last completed step: prices did not appear\nPOA-LIS 2027-09-10 2027-09-17 error: Date calendar prices did not load',
      },
      502,
    )
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('button', { name: 'Collect fares' }).click()

    await expect(page.getByText('Could not collect fares')).toBeVisible()
    await expect(page.getByTestId('status-error')).toContainText('API error (502)')
    await expect(page.getByTestId('status-error')).toContainText('Last scraper log:')
    await expect(page.getByTestId('status-error')).toContainText('opened the page')
    await expect(page.getByTestId('status-error')).toContainText(
      'last completed step: prices did not appear',
    )
    await expect(page.getByTestId('status-error')).toContainText(
      'Date calendar prices did not load',
    )
  })

  test('C6 collect is blocked for inverted range, unknown airports, and in-flight runs', async ({
    page,
  }) => {
    await mockCollect(page, sampleCollect, 200, 800)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()

    await page.getByLabel('Control departure window start').fill('2027-11-01')
    await expect(page.getByRole('button', { name: 'Collect fares' })).toBeDisabled()

    await page.getByLabel('Control departure window start').fill('2027-08-01')
    await expect(page.getByRole('button', { name: 'Collect fares' })).toBeEnabled()

    await page.getByRole('button', { name: 'Collect fares' }).click()
    await expect(page.getByRole('button', { name: 'Collecting…' })).toBeDisabled()
    await expect(page.getByText('Collection finished')).toBeVisible()
  })

  test('C6 collect stays disabled when the catalog does not contain the route', async ({
    page,
  }) => {
    await mockAirports(page, { airports: [{ iata: 'OPO', city: 'Porto' }] })
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByTestId('unknown-airport-hint')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Collect fares' })).toBeDisabled()
  })

  test('Control imports every incoming snapshot and shows the counts', async ({ page }) => {
    await mockImport(page, sampleIncomingImport, 200, 400)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByRole('button', { name: 'Import incoming snapshots' })).toBeEnabled()

    await page.getByRole('button', { name: 'Import incoming snapshots' }).click()
    await expect(page.getByRole('button', { name: 'Importing…' })).toBeDisabled()
    await expect(page.getByText('Importing incoming snapshots')).toBeVisible()

    await expect(page.getByText('Import finished')).toBeVisible()
    await expect(page.getByText('Imported 2 snapshot file(s)')).toBeVisible()
    await expect(page.getByText('inserted 5 new fare row(s)')).toBeVisible()
    await expect(page.getByText('quarantined 1 file(s)')).toBeVisible()
  })

  test('Control treats an empty incoming folder as success with zero files', async ({ page }) => {
    await mockImport(page, emptyIncomingImport)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('button', { name: 'Import incoming snapshots' }).click()

    await expect(page.getByText('Incoming folder is empty')).toBeVisible()
    await expect(page.getByText('Imported 0 snapshot file(s)')).toBeVisible()
    await expect(page.getByText('inserted 0 new fare row(s)')).toBeVisible()
    await expect(page.getByText('quarantined 0 file(s)')).toBeVisible()
    await expect(page.getByTestId('status-error')).toHaveCount(0)
  })

  test('Control incoming import failure is shown on the Control tab', async ({ page }) => {
    await mockImport(page, { error: 'import failed: incoming unreadable' }, 500)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('button', { name: 'Import incoming snapshots' }).click()

    await expect(page.getByText('Could not import incoming snapshots')).toBeVisible()
    await expect(page.getByTestId('status-error')).toContainText('API error (500)')
    await expect(page.getByTestId('status-error')).toContainText('incoming unreadable')
  })

  test('Control import stays available when collect is blocked by an unknown route', async ({
    page,
  }) => {
    await mockAirports(page, { airports: [{ iata: 'OPO', city: 'Porto' }] })
    await mockImport(page, emptyIncomingImport)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByRole('button', { name: 'Collect fares' })).toBeDisabled()
    await expect(page.getByRole('button', { name: 'Import incoming snapshots' })).toBeEnabled()
    await page.getByRole('button', { name: 'Import incoming snapshots' }).click()
    await expect(page.getByText('Incoming folder is empty')).toBeVisible()
  })

  test('R4 Registros lists collections and filters independently', async ({ page }) => {
    const collectionUrls: string[] = []
    await mockCollections(page, (url) => {
      collectionUrls.push(url.toString())
      if (url.searchParams.get('origin') === 'POA' && url.searchParams.get('destination') === 'LIS') {
        return samplePoaLisCollections
      }
      return sampleCollections
    })
    await page.goto('/')
    await expect(page.getByRole('tab', { name: 'Results' })).toBeVisible()
    await expect(page.getByRole('tab', { name: 'Control' })).toBeVisible()
    await expect(page.getByRole('tab', { name: 'Registros' })).toBeVisible()

    await chooseAirport(page, 'Results origin airport', 'POA', 'POA — Porto Alegre')
    await page.getByRole('tab', { name: 'Registros' }).click()

    const table = page.getByTestId('collections-table')
    await expect(table).toBeVisible()
    await expect(table).toContainText('OPO → GRU')
    await expect(table).toContainText('12/12/2026 06:00')
    await expect(table).toContainText('playwright-generic')
    await expect(table).toContainText('2')
    await expect(table).toContainText('10/09/2027, 01/10/2027')
    await expect(table).toContainText('POA → LIS')
    await expect(table).toContainText('11/12/2026 09:00')
    await expect(table).toContainText('3')
    await expect(page.getByTestId('clear-this-route')).toBeDisabled()
    await expect(page.getByTestId('clear-all-fares')).toBeEnabled()

    await chooseAirport(page, 'Registros origin airport', 'porto alegre', 'POA — Porto Alegre')
    await chooseAirport(page, 'Registros destination airport', 'Lisbon', 'LIS — Lisbon')
    await expect(table).toContainText('POA → LIS')
    await expect(table).not.toContainText('OPO → GRU')
    expect(collectionUrls.some((url) => url.includes('origin=POA') && url.includes('destination=LIS'))).toBe(
      true,
    )

    await page.getByRole('tab', { name: 'Results' }).click()
    await expect(page.getByLabel('Results origin airport')).toHaveValue('POA — Porto Alegre')
    await expect(page.getByLabel('Results destination airport')).toHaveValue('LIS — Lisbon')

    await page.getByRole('tab', { name: 'Registros' }).click()
    await expect(page.getByLabel('Registros origin airport')).toHaveValue('POA — Porto Alegre')
    await page.getByTestId('clear-records-filter').click()
    await expect(table).toContainText('OPO → GRU')
    await expect(table).toContainText('POA → LIS')
    expect(collectionUrls.at(-1)).not.toContain('origin=')
  })

  test('R4 Registros empty and API error states', async ({ page }) => {
    await mockCollections(page, () => emptyCollections)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Registros' }).click()
    await expect(page.getByTestId('status-empty')).toBeVisible()
    await expect(page.getByTestId('status-empty')).toContainText('No stored collections')
    await expect(page.getByTestId('collections-table')).toHaveCount(0)

    await mockCollections(page, () => ({ error: 'database error' }), 500)
    await page.getByRole('tab', { name: 'Results' }).click()
    await page.getByRole('tab', { name: 'Registros' }).click()
    await expect(page.getByTestId('status-error')).toBeVisible()
    await expect(page.getByTestId('status-error')).toContainText('Could not load collections')
    await expect(page.getByTestId('status-error')).toContainText('database error')
  })

  test('R5 opening a collection shows its rows and switching replaces them', async ({ page }) => {
    await mockCollections(page)
    await mockCollectionRows(page, (url) => {
      if (url.searchParams.get('origin') === 'OPO') {
        return sampleOpoGruRows
      }
      return samplePoaLisRows
    })
    await page.goto('/')
    await page.getByRole('tab', { name: 'Registros' }).click()
    await expect(page.getByTestId('collections-table')).toBeVisible()

    await page.getByTestId('open-collection-OPO-GRU-2026-12-12T09:00:00Z').click()
    const rows = page.getByTestId('collection-rows')
    await expect(rows).toBeVisible()
    await expect(rows).toContainText('Rows for OPO → GRU at 12/12/2026 06:00')
    await expect(rows).toContainText('10/09/2027')
    await expect(rows).toContainText('1750')
    await expect(rows).toContainText('BRL')
    await expect(rows).not.toContainText('2750')

    await page.getByTestId('open-collection-POA-LIS-2026-12-11T12:00:00Z').click()
    await expect(rows).toContainText('Rows for POA → LIS at 11/12/2026 09:00')
    await expect(rows).toContainText('2750')
    await expect(rows).toContainText('17/09/2027')
    await expect(rows).not.toContainText('1750')

    await page.getByTestId('close-collection').click()
    await expect(page.getByTestId('collection-rows')).toHaveCount(0)
  })

  test('R5 disappeared collection shows empty instead of another collection prices', async ({
    page,
  }) => {
    await mockCollections(page)
    await mockCollectionRows(page, () => emptyPoaLisRows)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Registros' }).click()
    await page.getByTestId('open-collection-POA-LIS-2026-12-11T12:00:00Z').click()

    await expect(page.getByTestId('status-empty')).toBeVisible()
    await expect(page.getByTestId('status-empty')).toContainText('No rows for this collection')
    await expect(page.getByTestId('collection-rows')).toHaveCount(0)
    await expect(page.getByTestId('collections-table')).toContainText('OPO → GRU')
    await expect(page.locator('#panel-records')).not.toContainText('1750')
  })

  test('R6 cancel leaves Core uncalled and the list unchanged', async ({ page }) => {
    const deleteUrls: string[] = []
    await mockCollections(page)
    await mockDeletes(page, ({ url }) => {
      deleteUrls.push(url.toString())
      return { body: { deleted_rows: 2 } }
    })
    await page.goto('/')
    await page.getByRole('tab', { name: 'Registros' }).click()
    await expect(page.getByTestId('collections-table')).toContainText('OPO → GRU')

    await page.getByTestId('clear-collection-OPO-GRU-2026-12-12T09:00:00Z').click()
    const confirm = page.getByTestId('clear-confirm')
    await expect(confirm).toBeVisible()
    await expect(confirm).toContainText('Clear this collection OPO → GRU at 12/12/2026 06:00')
    await expect(confirm).toContainText('Snapshot files')
    await page.getByTestId('clear-confirm-cancel').click()
    await expect(page.getByTestId('clear-confirm')).toHaveCount(0)
    await expect(page.getByTestId('collections-table')).toContainText('OPO → GRU')
    await expect(page.getByTestId('collections-table')).toContainText('POA → LIS')
    expect(deleteUrls).toHaveLength(0)

    await chooseAirport(page, 'Registros origin airport', 'porto alegre', 'POA — Porto Alegre')
    await chooseAirport(page, 'Registros destination airport', 'Lisbon', 'LIS — Lisbon')
    await page.getByTestId('clear-this-route').click()
    await expect(page.getByTestId('clear-confirm')).toContainText('Clear this route POA → LIS')
    await page.getByTestId('clear-confirm-cancel').click()
    expect(deleteUrls).toHaveLength(0)

    await page.getByTestId('clear-all-fares').click()
    await expect(page.getByTestId('clear-confirm')).toContainText('Clear all fare prices')
    await expect(page.getByTestId('clear-confirm')).toContainText('Snapshot files')
    await page.getByTestId('clear-confirm-cancel').click()
    await expect(page.getByTestId('collections-table')).toContainText('POA → LIS')
    expect(deleteUrls).toHaveLength(0)
  })

  test('R6 confirm clears a collection, a route, and all fare prices', async ({ page }) => {
    let collectionsBody = sampleCollections
    const deleteUrls: string[] = []
    await mockCollections(page, () => collectionsBody)
    await mockDeletes(page, ({ url }) => {
      deleteUrls.push(`${url.pathname}?${url.searchParams.toString()}`)
      if (url.pathname.endsWith('/v1/collections')) {
        collectionsBody = samplePoaLisCollections
        return { body: { deleted_rows: 2 } }
      }
      if (url.searchParams.get('origin') === 'POA') {
        collectionsBody = emptyCollections
        return { body: { deleted_rows: 3 } }
      }
      collectionsBody = emptyCollections
      return { body: { deleted_rows: 5 } }
    })
    await page.goto('/')
    await page.getByRole('tab', { name: 'Registros' }).click()
    await expect(page.getByTestId('clear-this-route')).toBeDisabled()

    await page.getByTestId('clear-collection-OPO-GRU-2026-12-12T09:00:00Z').click()
    await page.getByTestId('clear-confirm-submit').click()
    await expect(page.getByText('Fare prices cleared')).toBeVisible()
    await expect(page.getByTestId('collections-table')).not.toContainText('OPO → GRU')
    await expect(page.getByTestId('collections-table')).toContainText('POA → LIS')
    expect(deleteUrls[0]).toContain('/v1/collections?')
    expect(deleteUrls[0]).toContain('origin=OPO')
    expect(deleteUrls[0]).toContain('collected_at=2026-12-12T09%3A00%3A00Z')

    await chooseAirport(page, 'Registros origin airport', 'porto alegre', 'POA — Porto Alegre')
    await chooseAirport(page, 'Registros destination airport', 'Lisbon', 'LIS — Lisbon')
    await expect(page.getByTestId('clear-this-route')).toBeEnabled()
    await page.getByTestId('clear-this-route').click()
    await page.getByTestId('clear-confirm-submit').click()
    await expect(page.getByTestId('status-empty')).toContainText('No stored collections')
    expect(deleteUrls[1]).toContain('/v1/fares?')
    expect(deleteUrls[1]).toContain('origin=POA')
    expect(deleteUrls[1]).toContain('destination=LIS')

    collectionsBody = sampleCollections
    await page.getByTestId('clear-records-filter').click()
    await expect(page.getByTestId('collections-table')).toContainText('OPO → GRU')
    await page.getByTestId('clear-all-fares').click()
    await page.getByTestId('clear-confirm-submit').click()
    await expect(page.getByTestId('status-empty')).toContainText('No stored collections')
    expect(deleteUrls[2]).toMatch(/\/v1\/fares\?$/)

    await page.getByRole('tab', { name: 'Results' }).click()
    await expect(page.getByLabel('Results origin airport')).toBeVisible()
    await chooseAirport(page, 'Results origin airport', 'GRU', 'GRU — Sao Paulo')
    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByLabel('Control origin airport')).toBeVisible()
    await chooseAirport(page, 'Control destination airport', 'Lisbon', 'LIS — Lisbon')
  })

  test('R6 reloads Results when the cleared route is on the chart', async ({ page }) => {
    let remaining = true
    const historyUrls: string[] = []
    await mockCollections(page, () => (remaining ? samplePoaLisCollections : emptyCollections))
    await mockDeletes(page, () => {
      remaining = false
      return { body: { deleted_rows: 3 } }
    })
    await page.route('**/api/v1/fares/departures**', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(
          remaining
            ? sampleDepartures
            : { origin: 'POA', destination: 'LIS', departure_dates: [] },
        ),
      })
    })
    await page.route('**/api/v1/fares/history**', async (route) => {
      historyUrls.push(route.request().url())
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(sampleHistory),
      })
    })
    await page.goto('/')
    await page.getByRole('button', { name: 'Load history' }).click()
    await expect(page.getByTestId('fare-chart')).toBeVisible()
    expect(historyUrls).toHaveLength(1)

    await page.getByRole('tab', { name: 'Registros' }).click()
    await chooseAirport(page, 'Registros origin airport', 'porto alegre', 'POA — Porto Alegre')
    await chooseAirport(page, 'Registros destination airport', 'Lisbon', 'LIS — Lisbon')
    await page.getByTestId('clear-this-route').click()
    await page.getByTestId('clear-confirm-submit').click()
    await expect(page.getByText('Fare prices cleared')).toBeVisible()

    await page.getByRole('tab', { name: 'Results' }).click()
    await expect(page.locator('#panel-results').getByTestId('status-empty')).toBeVisible()
    await expect(page.locator('#panel-results').getByTestId('status-empty')).toContainText(
      'No fare history',
    )
    await expect(page.getByTestId('fare-chart')).toHaveCount(0)
  })

  test('R6 leaves Results unchanged when a different route is cleared', async ({ page }) => {
    const historyUrls: string[] = []
    await mockCollections(page)
    await mockHistory(page, sampleHistory)
    await mockDeletes(page, ({ url }) => {
      historyUrls.push(`delete:${url.pathname}`)
      return { body: { deleted_rows: 2 } }
    })
    await page.route('**/api/v1/fares/history**', async (route) => {
      historyUrls.push(route.request().url())
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(sampleHistory),
      })
    })
    await page.goto('/')
    await page.getByRole('button', { name: 'Load history' }).click()
    await expect(page.getByTestId('fare-chart')).toBeVisible()

    await page.getByRole('tab', { name: 'Registros' }).click()
    await page.getByTestId('clear-collection-OPO-GRU-2026-12-12T09:00:00Z').click()
    await page.getByTestId('clear-confirm-submit').click()
    await expect(page.getByText('Fare prices cleared')).toBeVisible()

    await page.getByRole('tab', { name: 'Results' }).click()
    await expect(page.getByTestId('fare-chart')).toBeVisible()
    expect(historyUrls.filter((url) => url.includes('/v1/fares/history'))).toHaveLength(1)
  })

  test('Control shows a selected tracking Collect times, adds, edits, removes, and keeps another tracking independent', async ({
    page,
  }) => {
    const secondRoute = {
      id: 2,
      origin: 'GRU',
      destination: 'OPO',
      from_date: '2027-11-01',
      to_date: '2027-11-20',
      created_at: '2026-12-22T14:00:00Z',
    }
    const timesByRoute: Record<number, string[]> = {
      1: ['10:00', '16:00'],
      2: ['10:00', '16:00'],
    }
    await mockTrackedRoutes(page, {
      tracked_routes: [sampleTrackedRoute, secondRoute],
    })
    await page.route('**/api/v1/collect-times**', async (route) => {
      const method = route.request().method()
      const url = new URL(route.request().url())
      const fromQuery = Number(url.searchParams.get('tracked_route_id') ?? '0')
      const payload =
        method === 'GET' || method === 'DELETE'
          ? null
          : (route.request().postDataJSON() as {
              tracked_route_id?: number
              time?: string
              from?: string
              to?: string
            })
      const trackedRouteId = payload?.tracked_route_id ?? fromQuery
      const times = timesByRoute[trackedRouteId] ?? ['10:00', '16:00']
      if (method === 'GET') {
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({
            tracked_route_id: trackedRouteId,
            timezone: 'America/Sao_Paulo',
            times,
          }),
        })
        return
      }
      if (method === 'POST') {
        const time = payload?.time ?? ''
        if (times.includes(time)) {
          await route.fulfill({
            status: 400,
            contentType: 'application/json',
            body: JSON.stringify({ error: 'time is already registered' }),
          })
          return
        }
        timesByRoute[trackedRouteId] = [...times, time].sort()
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({
            tracked_route_id: trackedRouteId,
            timezone: 'America/Sao_Paulo',
            times: timesByRoute[trackedRouteId],
          }),
        })
        return
      }
      if (method === 'PATCH') {
        const from = payload?.from ?? ''
        const to = payload?.to ?? ''
        if (!times.includes(from)) {
          await route.fulfill({
            status: 400,
            contentType: 'application/json',
            body: JSON.stringify({ error: 'time is not registered' }),
          })
          return
        }
        if (from !== to && times.includes(to)) {
          await route.fulfill({
            status: 400,
            contentType: 'application/json',
            body: JSON.stringify({ error: 'time is already registered' }),
          })
          return
        }
        timesByRoute[trackedRouteId] = times.map((value) => (value === from ? to : value)).sort()
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({
            tracked_route_id: trackedRouteId,
            timezone: 'America/Sao_Paulo',
            times: timesByRoute[trackedRouteId],
          }),
        })
        return
      }
      if (method === 'DELETE') {
        const time = url.searchParams.get('time') ?? ''
        timesByRoute[trackedRouteId] = times.filter((value) => value !== time)
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({
            tracked_route_id: trackedRouteId,
            timezone: 'America/Sao_Paulo',
            times: timesByRoute[trackedRouteId],
          }),
        })
        return
      }
      await route.fallback()
    })
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByTestId('collect-times-list')).toHaveCount(0)
    await page.getByRole('button', { name: 'POA → LIS (10/09/2027 → 17/09/2027)' }).click()
    await expect(page.getByTestId('toggle-collect-times')).toBeVisible()
    await expect(page.getByTestId('collect-times-list')).toHaveCount(0)
    await page.getByTestId('toggle-collect-times').click()
    await expect(page.getByTestId('collect-times-list')).toBeVisible()
    await expect(page.getByTestId('collect-time-10:00')).toHaveValue('10:00')
    await expect(page.getByTestId('collect-time-16:00')).toHaveValue('16:00')
    await page.getByTestId('collect-time-input').fill('12:30')
    await page.getByTestId('add-collect-time').click()
    await expect(page.getByTestId('collect-time-12:30')).toHaveValue('12:30')
    await page.getByTestId('collect-time-12:30').fill('13:15')
    await page.getByTestId('save-collect-time-12:30').click()
    await expect(page.getByTestId('collect-time-13:15')).toHaveValue('13:15')
    await expect(page.getByTestId('collect-time-12:30')).toHaveCount(0)
    await page.getByTestId('remove-collect-time-13:15').click()
    await expect(page.getByTestId('collect-time-13:15')).toHaveCount(0)
    await page.getByTestId('collect-time-input').fill('10:00')
    await page.getByTestId('add-collect-time').click()
    await expect(page.getByText('Could not update Collect times')).toBeVisible()
    await expect(page.getByTestId('status-error')).toContainText('already registered')
    await page.getByRole('button', { name: 'GRU → OPO (01/11/2027 → 20/11/2027)' }).click()
    await expect(page.getByTestId('collect-times-list')).toHaveCount(0)
    await page.getByTestId('toggle-collect-times').click()
    await expect(page.getByTestId('collect-time-10:00')).toHaveValue('10:00')
    await expect(page.getByTestId('collect-time-16:00')).toHaveValue('16:00')
    await expect(page.getByTestId('collect-time-13:15')).toHaveCount(0)
    await page.getByRole('button', { name: 'POA → LIS (10/09/2027 → 17/09/2027)' }).click()
    await expect(page.getByTestId('collect-times-list')).toHaveCount(0)
    await page.getByTestId('toggle-collect-times').click()
    await expect(page.getByTestId('collect-time-10:00')).toHaveValue('10:00')
    await expect(page.getByTestId('collect-time-16:00')).toHaveValue('16:00')
    await expect(page.getByTestId('collect-time-13:15')).toHaveCount(0)
  })

  test('T5 Control registers a tracked route and lists it', async ({ page }) => {
    let registered = false
    await page.route('**/api/v1/tracked-routes**', async (route) => {
      if (route.request().method() === 'POST') {
        registered = true
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(sampleTrackedRoute),
        })
        return
      }
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(registered ? sampleTrackedRoutes : emptyTrackedRoutes),
      })
    })
    await mockCollectRuns(page, emptyCollectRuns)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByText('No tracked routes yet')).toBeVisible()
    await page.getByRole('button', { name: 'Register for tracking' }).click()
    await expect(page.getByText('Route registered for tracking')).toBeVisible()
    await expect(page.getByTestId('tracked-routes-list')).toContainText('POA → LIS')
    await expect(page.getByTestId('toggle-collect-runs')).toBeVisible()
    await expect(page.getByText('No Collect runs for this route')).toHaveCount(0)
    await page.getByTestId('toggle-collect-runs').click()
    await expect(page.getByText('No Collect runs for this route')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Collect fares' })).toBeEnabled()
    await expect(page.getByRole('button', { name: 'Import incoming snapshots' })).toBeEnabled()
  })

  test('T5 selecting a tracked route lists Collect runs and opens the scraper log', async ({
    page,
  }) => {
    await mockTrackedRoutes(page, sampleTrackedRoutes)
    await mockCollectRuns(page, sampleCollectRuns)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('button', { name: 'POA → LIS (10/09/2027 → 17/09/2027)' }).click()
    await expect(page.getByTestId('collect-runs-list')).toHaveCount(0)
    await page.getByTestId('toggle-collect-runs').click()
    await expect(page.getByTestId('collect-runs-list')).toBeVisible()
    await expect(page.getByTestId('collect-runs-list')).toContainText('scheduled')
    await expect(page.getByTestId('collect-runs-list')).toContainText('failed')
    await expect(page.getByTestId('collect-runs-list')).toContainText('manual')
    await expect(page.getByTestId('collect-runs-list')).toContainText('imported')
    await expect(page.getByTestId('collect-runs-list')).toContainText('22/12/2026 16:00')
    await expect(page.getByTestId('collect-runs-list')).toContainText('15/12/2026 11:30')
    await page.getByRole('button', { name: 'Show log' }).first().click()
    await expect(page.getByTestId('scraper-log')).toContainText('prices did not appear')
    await expect(page.getByTestId('scraper-log')).toContainText('Date calendar prices did not load')
    await expect(page.getByTestId('scraper-log')).toContainText('10/09/2027')
  })

  test('T5 empty Collect-run list is clear', async ({ page }) => {
    await mockTrackedRoutes(page, sampleTrackedRoutes)
    await mockCollectRuns(page, emptyCollectRuns)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('button', { name: 'POA → LIS (10/09/2027 → 17/09/2027)' }).click()
    await expect(page.getByText('No Collect runs for this route')).toHaveCount(0)
    await page.getByTestId('toggle-collect-runs').click()
    await expect(page.getByText('No Collect runs for this route')).toBeVisible()
  })

  test('T5 tracked-route list API error is clear', async ({ page }) => {
    await mockTrackedRoutes(page, { error: 'database error' }, 500)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByText('Could not load tracked routes')).toBeVisible()
    await expect(page.getByTestId('status-error')).toContainText('database error')
  })

  test('T5 Collect-run list API error is clear', async ({ page }) => {
    await mockTrackedRoutes(page, sampleTrackedRoutes)
    await mockCollectRuns(page, { error: 'database error' }, 500)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('button', { name: 'POA → LIS (10/09/2027 → 17/09/2027)' }).click()
    await page.getByTestId('toggle-collect-runs').click()
    await expect(page.getByText('Could not load Collect runs')).toBeVisible()
    await expect(page.getByText('Could not load Collect runs').locator('..')).toContainText(
      'database error',
    )
  })

  test('Control deletes a tracking and hides its Collect runs', async ({ page }) => {
    let registered = true
    await page.route('**/api/v1/tracked-routes**', async (route) => {
      if (route.request().method() === 'DELETE') {
        registered = false
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({ id: 1, deleted_rows: 1 }),
        })
        return
      }
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(registered ? sampleTrackedRoutes : emptyTrackedRoutes),
      })
    })
    await mockCollectRuns(page, sampleCollectRuns)
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('button', { name: 'POA → LIS (10/09/2027 → 17/09/2027)' }).click()
    await page.getByTestId('toggle-collect-runs').click()
    await expect(page.getByTestId('collect-runs-list')).toContainText('imported')
    await page.getByTestId('delete-tracking-1').click()
    await expect(page.getByTestId('delete-tracking-confirm')).toContainText('Collected fares')
    await page.getByTestId('delete-tracking-cancel').click()
    await expect(page.getByTestId('tracked-routes-list')).toContainText('POA → LIS')
    await page.getByTestId('delete-tracking-1').click()
    await page.getByTestId('delete-tracking-submit').click()
    await expect(page.getByText('Tracking deleted')).toBeVisible()
    await expect(page.getByText('No tracked routes yet')).toBeVisible()
    await expect(page.getByTestId('collect-run-history')).toHaveCount(0)
    await expect(page.getByTestId('collect-runs-list')).toHaveCount(0)
    await expect(page.getByTestId('scraper-log')).toHaveCount(0)
    await expect(page.getByText('Collect-run history')).toHaveCount(0)
  })

  test('Collect now posts the registered tracking window', async ({ page }) => {
    const collectBodies: unknown[] = []
    await mockTrackedRoutes(page, sampleTrackedRoutes)
    await mockCollectRuns(page, emptyCollectRuns)
    await page.route((url) => url.pathname === '/api/v1/collect', async (route) => {
      collectBodies.push(route.request().postDataJSON())
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(sampleCollect),
      })
    })
    await page.goto('/')
    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByLabel('Control departure window start').fill('2027-10-01')
    await page.getByLabel('Control departure window end').fill('2027-10-31')
    await page.getByTestId('collect-now-1').click()
    await expect(page.getByText('Collection finished')).toBeVisible()
    expect(collectBodies).toEqual([
      {
        origin: 'POA',
        destination: 'LIS',
        from_date: '2027-09-10',
        to_date: '2027-09-17',
      },
    ])
  })

  test('T5 Results and Registros keep independent route state after tracking', async ({
    page,
  }) => {
    await mockTrackedRoutes(page, sampleTrackedRoutes)
    await mockCollectRuns(page, emptyCollectRuns)
    await mockCollections(page, () => sampleCollections)
    await page.goto('/')
    await chooseAirport(page, 'Results origin airport', 'porto alegre', 'POA — Porto Alegre')
    await page.getByRole('tab', { name: 'Control' }).click()
    await chooseAirport(page, 'Control origin airport', 'OPO', 'OPO — Porto')
    await page.getByRole('button', { name: 'POA → LIS (10/09/2027 → 17/09/2027)' }).click()
    await page.getByRole('tab', { name: 'Results' }).click()
    await expect(page.getByLabel('Results origin airport')).toHaveValue('POA — Porto Alegre')
    await page.getByRole('tab', { name: 'Registros' }).click()
    await expect(page.getByLabel('Registros origin airport')).toHaveValue('')
    await page.getByRole('tab', { name: 'Control' }).click()
    await expect(page.getByLabel('Control origin airport')).toHaveValue('OPO — Porto')
  })
})
