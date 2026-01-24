import { useQuery } from '@tanstack/react-query'
import { BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, Legend, ResponsiveContainer, PieChart, Pie, Cell, LineChart, Line } from 'recharts'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '../components/ui/card'
import { dataService } from '../services/dataService'

const COLORS = ['#0088FE', '#00C49F', '#FFBB28', '#FF8042', '#8884D8']

export default function Analytics() {
  const { data: dailyRevenue } = useQuery({
    queryKey: ['daily-revenue'],
    queryFn: dataService.getDailyRevenue,
  })

  const { data: statusDistribution } = useQuery({
    queryKey: ['status-distribution'],
    queryFn: dataService.getOrderStatusDistribution,
  })

  const { data: topCustomers } = useQuery({
    queryKey: ['top-customers'],
    queryFn: dataService.getTopCustomers,
  })

  const { data: revenueByCountry } = useQuery({
    queryKey: ['revenue-by-country'],
    queryFn: () => dataService.getRevenueByCountry(),
  })

  const { data: dataQuality } = useQuery({
    queryKey: ['data-quality'],
    queryFn: () => dataService.getDataQualityMetrics(),
  })

  return (
    <div className="space-y-6">
      <h1 className="text-3xl font-bold">Analytics</h1>

      <div className="grid gap-6 md:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Daily Revenue</CardTitle>
            <CardDescription>Last 30 days revenue trend</CardDescription>
          </CardHeader>
          <CardContent>
            <ResponsiveContainer width="100%" height={300}>
              <LineChart data={dailyRevenue}>
                <CartesianGrid strokeDasharray="3 3" />
                <XAxis dataKey="order_date" />
                <YAxis />
                <Tooltip />
                <Legend />
                <Line type="monotone" dataKey="total_revenue" stroke="#8884d8" name="Revenue" />
              </LineChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Order Status Distribution</CardTitle>
            <CardDescription>Current order statuses</CardDescription>
          </CardHeader>
          <CardContent>
            <ResponsiveContainer width="100%" height={300}>
              <PieChart>
                <Pie
                  data={statusDistribution}
                  cx="50%"
                  cy="50%"
                  labelLine={false}
                  label={({ name, percent }) => `${name}: ${(percent * 100).toFixed(0)}%`}
                  outerRadius={80}
                  fill="#8884d8"
                  dataKey="order_count"
                  nameKey="status"
                >
                  {statusDistribution?.map((entry, index) => (
                    <Cell key={`cell-${index}`} fill={COLORS[index % COLORS.length]} />
                  ))}
                </Pie>
                <Tooltip />
              </PieChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Top Customers</CardTitle>
            <CardDescription>By total order value</CardDescription>
          </CardHeader>
          <CardContent>
            <ResponsiveContainer width="100%" height={300}>
              <BarChart data={topCustomers}>
                <CartesianGrid strokeDasharray="3 3" />
                <XAxis dataKey="customer_id" />
                <YAxis />
                <Tooltip />
                <Legend />
                <Bar dataKey="total_spent" fill="#8884d8" name="Total Spent" />
              </BarChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Revenue by Country</CardTitle>
            <CardDescription>Geographic distribution</CardDescription>
          </CardHeader>
          <CardContent>
            <ResponsiveContainer width="100%" height={300}>
              <BarChart data={revenueByCountry} layout="horizontal">
                <CartesianGrid strokeDasharray="3 3" />
                <XAxis type="number" />
                <YAxis dataKey="country" type="category" />
                <Tooltip />
                <Legend />
                <Bar dataKey="total_revenue" fill="#82ca9d" name="Revenue" />
              </BarChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>
      </div>

      {dataQuality && (
        <Card>
          <CardHeader>
            <CardTitle>Data Quality Metrics</CardTitle>
            <CardDescription>Overall data health score: {dataQuality.overall_score}%</CardDescription>
          </CardHeader>
          <CardContent>
            <div className="space-y-4">
              <div className="flex justify-between">
                <span className="text-sm text-muted-foreground">Total Records</span>
                <span className="font-semibold">{dataQuality.total_records}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-sm text-muted-foreground">Complete Records</span>
                <span className="font-semibold">{dataQuality.complete_records}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-sm text-muted-foreground">Null Values</span>
                <span className="font-semibold text-destructive">{dataQuality.null_count}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-sm text-muted-foreground">Duplicate Records</span>
                <span className="font-semibold text-destructive">{dataQuality.duplicate_count}</span>
              </div>
            </div>
          </CardContent>
        </Card>
      )}
    </div>
  )
}
