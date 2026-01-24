import { NavLink } from 'react-router-dom'
import { Home, ShoppingCart, CreditCard, Truck, BarChart3 } from 'lucide-react'
import { cn } from '../lib/utils'

export default function Navigation() {
  const navItems = [
    { path: '/', label: 'Dashboard', icon: Home },
    { path: '/orders', label: 'Orders', icon: ShoppingCart },
    { path: '/payments', label: 'Payments', icon: CreditCard },
    { path: '/shipments', label: 'Shipments', icon: Truck },
    { path: '/analytics', label: 'Analytics', icon: BarChart3 },
  ]

  return (
    <nav className="w-64 border-r bg-card p-6">
      <div className="mb-8">
        <h1 className="text-2xl font-bold text-foreground">Order Platform</h1>
      </div>
      <div className="space-y-2">
        {navItems.map(({ path, label, icon: Icon }) => (
          <NavLink
            key={path}
            to={path}
            className={({ isActive }) =>
              cn(
                'flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
                isActive
                  ? 'bg-primary text-primary-foreground'
                  : 'text-muted-foreground hover:bg-accent hover:text-accent-foreground'
              )
            }
          >
            <Icon className="h-5 w-5" />
            {label}
          </NavLink>
        ))}
      </div>
    </nav>
  )
}
