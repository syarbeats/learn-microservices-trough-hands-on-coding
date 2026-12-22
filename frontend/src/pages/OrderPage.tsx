import { Link, useParams } from 'react-router'
import { ApiError } from '../api/client'
import { useOrder } from '../api/queries'
import type { Order } from '../api/types'
import { Notice } from '../components/Notice'
import { formatDateTime, formatMoney } from '../lib/format'
import styles from './OrderPage.module.css'
import { NotFoundPage } from './NotFoundPage'

export function OrderPage() {
  const id = Number(useParams().orderId)
  return Number.isInteger(id) && id > 0 ? <OrderDetails id={id} /> : <NotFoundPage />
}

function OrderDetails({ id }: { id: number }) {
  const { data: order, error, isError, refetch } = useOrder(id)

  if (error instanceof ApiError && error.status === 404) {
    return (
      <div className="empty">
        <h1>There is no order #{id}</h1>
        <Link to="/orders" className="key">
          See all orders
        </Link>
      </div>
    )
  }

  return (
    <>
      <div className="page-head">
        <h1>Order #{id}</h1>
        {order && (
          <p className="soft">
            Placed {formatDateTime(order.createdAt)} by {order.customerEmail}
          </p>
        )}
      </div>
      {isError && <Notice onRetry={() => void refetch()}>{error.message}</Notice>}
      {!order && !isError && <p role="status">Loading order…</p>}
      {order && (
        <>
          <Progress order={order} />
          <Lines order={order} />
        </>
      )}
    </>
  )
}

function Progress({ order }: { order: Order }) {
  const pending = order.status === 'PENDING'

  return (
    <ol className={styles.progress} aria-live="polite">
      <li className={styles.done}>
        <h2>Order received</h2>
        <p>We have your order and the prices are fixed.</p>
      </li>
      <li className={pending ? styles.active : styles.done} aria-current={pending ? 'step' : undefined}>
        <h2>{pending ? 'Checking stock' : 'Stock checked'}</h2>
        <p>{pending ? 'This usually takes a second or two.' : 'Every item was checked together.'}</p>
      </li>
      {order.status === 'PENDING' && (
        <li>
          <h2>Confirmation</h2>
          <p>You get an email either way.</p>
        </li>
      )}
      {order.status === 'CONFIRMED' && (
        <li className={styles.done}>
          <h2>Confirmed</h2>
          <p>Your items are reserved. We sent an email to {order.customerEmail}.</p>
        </li>
      )}
      {order.status === 'REJECTED' && (
        <li className={styles.declined}>
          <h2>Declined</h2>
          <p>{declineReason(order)} Nothing was reserved. Order again with fewer items.</p>
        </li>
      )}
    </ol>
  )
}

/** inventory-service only knows product ids; the order has the names. */
function declineReason({ statusReason, lines }: Order) {
  const productId = Number(statusReason?.match(/^Insufficient stock for product (\d+)$/)?.[1])
  const line = lines.find((candidate) => candidate.productId === productId)
  if (line) {
    return `There is not enough stock for ${line.quantity} × ${line.productName}.`
  }
  return statusReason ? `${statusReason}.` : 'The order could not be fulfilled.'
}

function Lines({ order }: { order: Order }) {
  return (
    <div className="table-scroll">
      <table>
        <thead>
          <tr>
            <th scope="col">Item</th>
            <th scope="col" className="number wide-only">
              Price
            </th>
            <th scope="col" className="number">
              Quantity
            </th>
            <th scope="col" className="number">
              Total
            </th>
          </tr>
        </thead>
        <tbody>
          {order.lines.map((line) => (
            <tr key={line.productId}>
              <td>{line.productName}</td>
              <td className="number wide-only">{formatMoney(line.unitPrice)}</td>
              <td className="number">{line.quantity}</td>
              <td className="number">{formatMoney(line.unitPrice * line.quantity)}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <th scope="row">Order total</th>
            <td className="wide-only" />
            <td />
            <td className="number">
              <strong>{formatMoney(order.total)}</strong>
            </td>
          </tr>
        </tfoot>
      </table>
    </div>
  )
}
