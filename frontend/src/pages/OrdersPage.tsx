import { Link } from 'react-router'
import { useOrders } from '../api/queries'
import { Notice } from '../components/Notice'
import { OrderStatusLabel } from '../components/OrderStatusLabel'
import { formatDateTime, formatMoney } from '../lib/format'

export function OrdersPage() {
  const orders = useOrders()
  const newestFirst = orders.data?.toSorted((a, b) => b.id - a.id)

  return (
    <>
      <div className="page-head">
        <h1>Orders</h1>
      </div>
      {orders.isPending && <p role="status">Loading orders…</p>}
      {orders.isError && <Notice onRetry={() => void orders.refetch()}>{orders.error.message}</Notice>}
      {newestFirst?.length === 0 && (
        <div className="empty">
          <p>No orders yet.</p>
          <Link to="/" className="key">
            Browse the shop
          </Link>
        </div>
      )}
      {newestFirst && newestFirst.length > 0 && (
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th scope="col">Order</th>
                <th scope="col" className="wide-only">Placed</th>
                <th scope="col" className="wide-only">Customer</th>
                <th scope="col">Status</th>
                <th scope="col" className="number">
                  Total
                </th>
              </tr>
            </thead>
            <tbody>
              {newestFirst.map((order) => (
                <tr key={order.id}>
                  <td>
                    <Link to={`/orders/${order.id}`}>#{order.id}</Link>
                  </td>
                  <td className="wide-only">{formatDateTime(order.createdAt)}</td>
                  <td className="wide-only">{order.customerEmail}</td>
                  <td>
                    <OrderStatusLabel status={order.status} />
                  </td>
                  <td className="number">{formatMoney(order.total)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}
