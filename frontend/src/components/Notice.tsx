import type { ReactNode } from 'react'

/** Problem with a way out: what went wrong, and optionally a button to try again. */
export function Notice({ children, onRetry }: { children: ReactNode; onRetry?: () => void }) {
  return (
    <div className="notice" role="alert">
      <p>{children}</p>
      {onRetry && (
        <button type="button" className="key" onClick={onRetry}>
          Try again
        </button>
      )}
    </div>
  )
}
