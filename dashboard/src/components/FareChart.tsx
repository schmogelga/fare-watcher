import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { seriesToChartRows } from '../api/chartData'
import {
  assignDepartureDateColors,
  chartLineColor,
  chartLineDot,
  chartLineZIndex,
} from '../api/departureDateColors'
import type { SeriesPoint } from '../api/types'
import { formatDisplayDate } from '../displayDates'

export type FareChartProps = {
  series: SeriesPoint[]
  departureDates: string[]
}

export function FareChart({ series, departureDates }: FareChartProps) {
  const rows = seriesToChartRows(series, departureDates)
  const ranks = assignDepartureDateColors(series, departureDates)

  if (rows.length === 0) {
    return null
  }

  return (
    <section className="panel chart-panel" aria-label="Historical fare lines">
      <h2>Price history</h2>
      <p className="hint">One line per selected departure (min price per collection day).</p>
      <div className="chart-wrap" data-testid="fare-chart">
        <ResponsiveContainer width="100%" height={320}>
          <LineChart data={rows} margin={{ top: 8, right: 16, left: 0, bottom: 8 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="var(--grid)" />
            <XAxis
              dataKey="calendar_day"
              tick={{ fontSize: 12 }}
              tickFormatter={(value: string) => formatDisplayDate(value)}
            />
            <YAxis
              tick={{ fontSize: 12 }}
              width={56}
              label={{ value: 'Price', angle: -90, position: 'insideLeft', offset: 10 }}
            />
            <Tooltip
              labelFormatter={(value) => formatDisplayDate(String(value))}
            />
            <Legend />
            {departureDates.map((date) => (
              <Line
                key={date}
                type="monotone"
                dataKey={date}
                name={formatDisplayDate(date)}
                stroke={chartLineColor(date, ranks)}
                strokeWidth={2}
                zIndex={chartLineZIndex(date, ranks)}
                dot={chartLineDot(date, ranks)}
                connectNulls
                isAnimationActive={false}
              />
            ))}
          </LineChart>
        </ResponsiveContainer>
      </div>
    </section>
  )
}
