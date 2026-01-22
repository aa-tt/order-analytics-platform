import { useQuery } from '@tanstack/react-query'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '../components/ui/card'
import { dataService } from '../services/dataService'

export default function Dashboard() {
  const { data: metrics, isLoading } = useQuery({
    queryKey: ['realtime-metrics'],
    queryFn: dataService.getRealTimeMetrics,
    refetchInterval: 5000,
  })

  const { data: revenue } = useQuery({
    queryKey: ['daily-revenue'],
    queryFn: dataService.getDailyRevenue,
  })

  if (isLoading) {
    return (
      <div className="space-y-6">
        <h1 className="text-3xl font-bold">Dashboard</h1>
        <div className="grid gap-6 md:grid-cols-2 lg:grid-cols-4">
          {[1, 2, 3, 4].map((i) => (
            <Card key={i}>
              <CardHeader>
                <div className="h-4 w-24 animate-pulse rounded bg-muted" />
              </CardHeader>
              <CardContent>
                <div className="h-8 w-16 animate-pulse rounded bg-muted" />
              </CardContent>
            </Card>
          ))}
        </div>
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <h1 className="text-3xl font-bold">Dashboard</h1>
      
      <div className="grid gap-6 md:grid-cols-2 lg:grid-cols-4">
        <Card>
          <CardHeader>
            <CardDescription>Total Orders</CardDescription>
            <CardTitle className="text-3xl">{metrics?.totalOrders || 0}</CardTitle>
          </CardHeader>
        </Card>

        <Card>
          <CardHeader>
            <CardDescription>Active Orders</CardDescription>
            <CardTitle className="text-3xl">{metrics?.activeOrders || 0}</CardTitle>
          </CardHeader>
        </Card>

        <Card>
          <CardHeader>
            <CardDescription>Today's Revenue</CardDescription>
            <CardTitle className="text-3xl">
              ${revenue?.[0]?.total_revenue?.toFixed(2) || '0.00'}
            </CardTitle>
          </CardHeader>
        </Card>

        <Card>
          <CardHeader>
            <CardDescription>Avg Processing Time</CardDescription>
            <CardTitle className="text-3xl">
              {metrics?.avgProcessingTime?.toFixed(1) || 0}s
            </CardTitle>
          </CardHeader>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Real-Time Metrics</CardTitle>
          <CardDescription>Live order processing statistics</CardDescription>
        </CardHeader>
        <CardContent>
          <div className="space-y-4">
            <div className="flex justify-between">
              <span className="text-sm text-muted-foreground">Pending Orders</span>
              <span className="font-semibold">{metrics?.pendingOrders || 0}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-sm text-muted-foreground">Processing Orders</span>
              <span className="font-semibold">{metrics?.processingOrders || 0}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-sm text-muted-foreground">Completed Orders</span>
              <span className="font-semibold">{metrics?.completedOrders || 0}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-sm text-muted-foreground">Failed Orders</span>
              <span className="font-semibold text-destructive">{metrics?.failedOrders || 0}</span>
            </div>
          </div>
        </CardContent>
      </Card>
    </div>
  )
}
