import { Link } from 'react-router'

export function NotFoundPage() {
  return (
    <div className="empty">
      <h1>There is no page here</h1>
      <p>The address may be mistyped.</p>
      <Link to="/" className="key">
        Go to the shop
      </Link>
    </div>
  )
}
