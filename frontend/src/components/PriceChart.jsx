import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { formatDate, formatMoney } from '../utils/format.js';

export default function PriceChart({ points = [], height = 260, emptyLabel }) {
  if (!points || points.length < 2) {
    return (
      <div className="empty" style={{ padding: 26 }}>
        <p>{emptyLabel}</p>
      </div>
    );
  }

  const data = points.map((point) => ({
    date: point.date,
    label: new Date(point.date).toLocaleDateString('en-IN', { day: '2-digit', month: 'short' }),
    price: Number(point.pricePerKg),
  }));

  return (
    <div style={{ width: '100%', height }}>
      <ResponsiveContainer>
        <AreaChart data={data} margin={{ top: 8, right: 8, left: -12, bottom: 0 }}>
          <defs>
            <linearGradient id="priceFill" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="#3F7655" stopOpacity={0.28} />
              <stop offset="100%" stopColor="#3F7655" stopOpacity={0.02} />
            </linearGradient>
          </defs>
          <CartesianGrid stroke="#EDE9E1" vertical={false} />
          <XAxis
            dataKey="label"
            tick={{ fontSize: 11, fill: '#748078' }}
            tickLine={false}
            axisLine={{ stroke: '#E7E2D9' }}
            minTickGap={24}
          />
          <YAxis
            tick={{ fontSize: 11, fill: '#748078' }}
            tickLine={false}
            axisLine={false}
            width={54}
            tickFormatter={(value) => `₹${value}`}
          />
          <Tooltip
            contentStyle={{
              borderRadius: 12,
              border: '1px solid #E7E2D9',
              fontSize: 12,
              boxShadow: '0 10px 30px -18px rgba(30,58,43,0.35)',
            }}
            labelFormatter={(label, payload) =>
              payload?.[0]?.payload?.date ? formatDate(payload[0].payload.date) : label
            }
            formatter={(value) => [formatMoney(value), 'Price / kg']}
          />
          <Area
            type="monotone"
            dataKey="price"
            stroke="#3F7655"
            strokeWidth={2}
            fill="url(#priceFill)"
            dot={{ r: 2.5, fill: '#3F7655', strokeWidth: 0 }}
            activeDot={{ r: 4 }}
            isAnimationActive={false}
          />
        </AreaChart>
      </ResponsiveContainer>
    </div>
  );
}
