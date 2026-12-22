import { useMessages } from '../api/queries'
import { Notice } from '../components/Notice'
import { formatDateTime } from '../lib/format'
import styles from './MessagesPage.module.css'

export function MessagesPage() {
  const messages = useMessages()

  return (
    <>
      <div className="page-head">
        <h1>Messages</h1>
        <p className="lead">
          The last 50 emails to customers. This is a demo, so they are recorded here instead of being
          delivered.
        </p>
      </div>
      {messages.isPending && <p role="status">Loading messages…</p>}
      {messages.isError && (
        <Notice onRetry={() => void messages.refetch()}>{messages.error.message}</Notice>
      )}
      {messages.data?.length === 0 && <p>No messages yet. Place an order to send the first one.</p>}
      <ul className={styles.messages}>
        {messages.data?.map((message) => (
          <li key={`${message.sentAt} ${message.subject}`}>
            <h2>{message.subject}</h2>
            <p className="soft">
              To {message.to}, {formatDateTime(message.sentAt)}
            </p>
            <p>{message.body}</p>
          </li>
        ))}
      </ul>
    </>
  )
}
