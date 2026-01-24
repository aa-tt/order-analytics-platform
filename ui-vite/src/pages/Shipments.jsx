import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Truck, Package } from 'lucide-react'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '../components/ui/card'
import { Button } from '../components/ui/button'
import { Badge } from '../components/ui/badge'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '../components/ui/dialog'
import { Input } from '../components/ui/input'
import { Label } from '../components/ui/label'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '../components/ui/select'
import { gatewayClient } from '../services/api'

const statusColors = {
  PENDING: 'secondary',
  CONFIRMED: 'default',
  PICKED_UP: 'default',
  IN_TRANSIT: 'default',
  OUT_FOR_DELIVERY: 'default',
  DELIVERED: 'outline',
  FAILED: 'destructive',
  CANCELLED: 'destructive',
}

export default function Shipments() {
  const [open, setOpen] = useState(false)
  const [orderId, setOrderId] = useState('')
  const [customerId, setCustomerId] = useState('')
  const [shippingAddress, setShippingAddress] = useState('')
  const [carrier, setCarrier] = useState('FEDEX')
  const [shippingMethod, setShippingMethod] = useState('STANDARD')
  const queryClient = useQueryClient()

  const { data: shipments, isLoading } = useQuery({
    queryKey: ['shipments'],
    queryFn: async () => {
      const response = await gatewayClient.get('/shipments/list')
      return response.data
    },
  })

  const { data: orders } = useQuery({
    queryKey: ['orders'],
    queryFn: async () => {
      const response = await gatewayClient.get('/api/v1/orders')
      return response.data
    },
  })

  const createShipmentMutation = useMutation({
    mutationFn: async (shipmentData) => {
      const response = await gatewayClient.post('/shipments', shipmentData)
      return response.data
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['shipments'] })
      setOpen(false)
      resetForm()
    },
  })

  const resetForm = () => {
    setOrderId('')
    setCustomerId('')
    setShippingAddress('')
    setCarrier('FEDEX')
    setShippingMethod('STANDARD')
  }

  const loadFromOrder = () => {
    if (orders && orders.length > 0) {
      const randomOrder = orders[Math.floor(Math.random() * orders.length)]
      setOrderId(randomOrder.orderId)
      setCustomerId(randomOrder.customerId)
      setShippingAddress(randomOrder.shippingAddress || '123 Main St')
    }
  }

  const handleSubmit = (e) => {
    e.preventDefault()
    createShipmentMutation.mutate({
      orderId,
      customerId,
      shippingAddress,
      carrier,
      shippingMethod,
    })
  }

  const parseJavaDate = (dateArray) => {
    if (!dateArray || !Array.isArray(dateArray)) return new Date()
    const [year, month, day, hour = 0, minute = 0, second = 0] = dateArray
    return new Date(year, month - 1, day, hour, minute, second)
  }

  if (isLoading) {
    return (
      <div className="space-y-6">
        <h1 className="text-3xl font-bold">Shipments</h1>
        <div className="h-64 animate-pulse rounded-lg bg-muted" />
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <h1 className="text-3xl font-bold">Shipments</h1>
        <Dialog open={open} onOpenChange={setOpen}>
          <DialogTrigger asChild>
            <Button>
              <Truck className="mr-2 h-4 w-4" />
              Create Shipment
            </Button>
          </DialogTrigger>
          <DialogContent>
            <DialogHeader>
              <DialogTitle>Create Shipment</DialogTitle>
              <DialogDescription>
                Create a shipment for an order
              </DialogDescription>
            </DialogHeader>
            <form onSubmit={handleSubmit}>
              <div className="space-y-4 py-4">
                <div className="space-y-2">
                  <Label htmlFor="orderId">Order ID</Label>
                  <Input
                    id="orderId"
                    value={orderId}
                    onChange={(e) => setOrderId(e.target.value)}
                    required
                  />
                </div>

                <div className="space-y-2">
                  <Label htmlFor="customerId">Customer ID</Label>
                  <Input
                    id="customerId"
                    value={customerId}
                    onChange={(e) => setCustomerId(e.target.value)}
                    required
                  />
                </div>

                <div className="space-y-2">
                  <Label htmlFor="shippingAddress">Shipping Address</Label>
                  <Input
                    id="shippingAddress"
                    value={shippingAddress}
                    onChange={(e) => setShippingAddress(e.target.value)}
                    required
                  />
                </div>

                <div className="grid grid-cols-2 gap-4">
                  <div className="space-y-2">
                    <Label htmlFor="carrier">Carrier</Label>
                    <Select value={carrier} onValueChange={setCarrier}>
                      <SelectTrigger>
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="FEDEX">FedEx</SelectItem>
                        <SelectItem value="UPS">UPS</SelectItem>
                        <SelectItem value="DHL">DHL</SelectItem>
                        <SelectItem value="USPS">USPS</SelectItem>
                        <SelectItem value="BLUE_DART">Blue Dart</SelectItem>
                      </SelectContent>
                    </Select>
                  </div>

                  <div className="space-y-2">
                    <Label htmlFor="shippingMethod">Method</Label>
                    <Select value={shippingMethod} onValueChange={setShippingMethod}>
                      <SelectTrigger>
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="STANDARD">Standard</SelectItem>
                        <SelectItem value="EXPRESS">Express</SelectItem>
                        <SelectItem value="OVERNIGHT">Overnight</SelectItem>
                      </SelectContent>
                    </Select>
                  </div>
                </div>
              </div>

              <DialogFooter>
                <Button type="button" variant="outline" onClick={() => setOpen(false)}>
                  Cancel
                </Button>
                <Button type="button" variant="secondary" onClick={loadFromOrder}>
                  Load from Order
                </Button>
                <Button type="submit" disabled={createShipmentMutation.isPending}>
                  {createShipmentMutation.isPending ? 'Creating...' : 'Create Shipment'}
                </Button>
              </DialogFooter>
            </form>
          </DialogContent>
        </Dialog>
      </div>

      <div className="grid gap-6 md:grid-cols-3">
        <Card>
          <CardHeader className="flex flex-row items-center justify-between space-y-0 pb-2">
            <CardTitle className="text-sm font-medium">Total Shipments</CardTitle>
            <Package className="h-4 w-4 text-muted-foreground" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold">{shipments?.length || 0}</div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between space-y-0 pb-2">
            <CardTitle className="text-sm font-medium">In Transit</CardTitle>
            <Truck className="h-4 w-4 text-muted-foreground" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold">
              {shipments?.filter(s => s.status === 'IN_TRANSIT').length || 0}
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between space-y-0 pb-2">
            <CardTitle className="text-sm font-medium">Delivered</CardTitle>
            <Package className="h-4 w-4 text-muted-foreground" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold">
              {shipments?.filter(s => s.status === 'DELIVERED').length || 0}
            </div>
          </CardContent>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Shipment Tracking</CardTitle>
          <CardDescription>Track all shipments</CardDescription>
        </CardHeader>
        <CardContent>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Tracking Number</TableHead>
                <TableHead>Order ID</TableHead>
                <TableHead>Customer</TableHead>
                <TableHead>Carrier</TableHead>
                <TableHead>Method</TableHead>
                <TableHead>Status</TableHead>
                <TableHead>Created</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {shipments?.map((shipment) => (
                <TableRow key={shipment.trackingNumber || shipment.id}>
                  <TableCell className="font-medium font-mono text-xs">
                    {shipment.trackingNumber || 'N/A'}
                  </TableCell>
                  <TableCell>{shipment.orderId}</TableCell>
                  <TableCell>{shipment.customerId}</TableCell>
                  <TableCell>{shipment.carrier || 'N/A'}</TableCell>
                  <TableCell>{shipment.shippingMethod || 'N/A'}</TableCell>
                  <TableCell>
                    <Badge variant={statusColors[shipment.status] || 'secondary'}>
                      {shipment.status}
                    </Badge>
                  </TableCell>
                  <TableCell>
                    {shipment.createdAt ? parseJavaDate(shipment.createdAt).toLocaleDateString() : 'N/A'}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </CardContent>
      </Card>
    </div>
  )
}
