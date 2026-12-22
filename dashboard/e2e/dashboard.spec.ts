import { expect, test, type Page } from '@playwright/test'
import { emptyHistory, sampleAirports, sampleHistory } from './fixtures'

async function mockAirports(page: Page, body: unknown = sampleAirports, status = 200) {
  await page.route('**/api/v1/airports**', async (route) => {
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

async function chooseAirport(page: Page, fieldLabel: string, query: string, optionName: string) {
  const input = page.getByLabel(fieldLabel)
  await input.click()
  await input.fill(query)
  await page.getByRole('option', { name: optionName }).click()
  await expect(input).toHaveValue(optionName)
}

test.describe('Fare Watcher dashboard (M5 + C3)', () => {
  test.beforeEach(async ({ page }) => {
    await mockAirports(page)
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

  test('M5.1 route + multi-date selection enables load', async ({ page }) => {
    await page.goto('/')
    await expect(page.getByText('Fare Watcher')).toBeVisible()

    await page.getByRole('button', { name: 'Remove 2027-09-10' }).click()
    await expect(page.getByTestId('selection-hint')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Load history' })).toBeDisabled()

    await page.getByLabel('Departure date to add').fill('2027-09-10')
    await page.getByRole('button', { name: 'Add' }).click()
    await expect(page.getByRole('button', { name: 'Load history' })).toBeEnabled()

    await chooseAirport(page, 'Results origin airport', 'POA', 'POA — Porto Alegre')
    await chooseAirport(page, 'Results destination airport', 'LIS', 'LIS — Lisbon')
    await expect(page.getByLabel('Selected departure dates').getByRole('listitem')).toHaveCount(2)
  })

  test('M5.2–M5.3 chart and highlights from mocked API', async ({ page }) => {
    await mockHistory(page, sampleHistory)
    await page.goto('/')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('fare-chart')).toBeVisible()
    await expect(page.getByTestId('cheapest-departure')).toContainText('2027-09-17')
    await expect(page.getByTestId('cheapest-departure')).toContainText('795')
    await expect(page.getByTestId('best-buy-moments')).toContainText('2027-09-10')
    await expect(page.getByTestId('best-buy-moments')).toContainText('2026-12-02')

    await page.getByRole('tab', { name: 'Control' }).click()
    await page.getByRole('tab', { name: 'Results' }).click()
    await expect(page.getByTestId('fare-chart')).toBeVisible()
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
    await page.route('**/api/v1/fares/history**', async (route) => {
      await route.abort('connectionfailed')
    })
    await page.goto('/')
    await page.getByRole('button', { name: 'Load history' }).click()

    await expect(page.getByTestId('status-error')).toBeVisible()
    await expect(page.getByTestId('status-error')).toContainText('Could not reach the Core API')
  })
})
