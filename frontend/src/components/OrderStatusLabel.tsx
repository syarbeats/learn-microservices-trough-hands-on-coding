import type { OrderStatus } from '../api/types'
import styles from './OrderStatusLabel.module.css'

const labels: Record<OrderStatus, string> = {
  PENDING: 'Checking stock',
  CONFIRMED: 'Confirmed',
  REJECTED: 'Declined',
}

export function OrderStatusLabel({ status }: { status: OrderStatus }) {
  return <span className={`${styles.status} ${styles[status]}`}>{labels[status]}</span>
}
