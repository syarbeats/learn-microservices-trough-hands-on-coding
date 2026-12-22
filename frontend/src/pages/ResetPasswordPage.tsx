import type { FormEvent } from 'react'
import { Link, useLocation } from 'react-router'
import { useResetPassword } from '../api/queries'
import { Notice } from '../components/Notice'
import styles from '../components/UserForm.module.css'

/** Where the link in the reset email leads: /reset-password#token */
export function ResetPasswordPage() {
  const reset = useResetPassword()
  const token = useLocation().hash.slice(1)

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    reset.mutate({ token, password: String(new FormData(event.currentTarget).get('password')) })
  }

  if (reset.isSuccess) {
    return (
      <div className="empty">
        <h1>Password changed</h1>
        <p className="lead">You are logged out everywhere your old password was used.</p>
        <Link to="/login" className="key primary">
          Log in
        </Link>
      </div>
    )
  }
  return (
    <>
      <div className="page-head">
        <h1>Choose a new password</h1>
      </div>
      {token ? (
        <form className={styles.form} onSubmit={submit}>
          <label className="field">
            New password (at least 8 characters)
            <input
              type="password"
              name="password"
              required
              minLength={8}
              maxLength={128}
              autoComplete="new-password"
            />
          </label>
          {reset.isError && (
            <Notice>
              {reset.error.message} <Link to="/forgot-password">Send a new link</Link>
            </Notice>
          )}
          <button className="key primary" disabled={reset.isPending}>
            {reset.isPending ? 'Saving…' : 'Save password'}
          </button>
        </form>
      ) : (
        <Notice>
          This link is incomplete. Copy all of it from the email, or{' '}
          <Link to="/forgot-password">ask for a new one</Link>.
        </Notice>
      )}
    </>
  )
}
