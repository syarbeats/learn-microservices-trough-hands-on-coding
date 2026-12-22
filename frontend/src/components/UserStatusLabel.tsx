import type { UserStatus } from '../api/types'
import styles from './UserStatusLabel.module.css'

const labels: Record<UserStatus, string> = {
  ACTIVE: 'Active',
  DEACTIVATED: 'Deactivated',
}

export function UserStatusLabel({ status }: { status: UserStatus }) {
  return <span className={styles[status]}>{labels[status]}</span>
}
