import type { FormEvent } from 'react'
import { Link } from 'react-router'
import { useForgotPassword } from '../api/queries'
import { Notice } from '../components/Notice'
import styles from '../components/UserForm.module.css'

export function ForgotPasswordPage() {
  const forgot = useForgotPassword()

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    forgot.mutate(String(new FormData(event.currentTarget).get('email')).trim())
  }

  if (forgot.isSuccess) {
    return (
      <div className="empty">
        <h1>Check your email</h1>
        <p className="lead">
          If {forgot.variables} has an account, a link to choose a new password is on its way. It
          works for 1 hour. Check your spam folder too.
        </p>
        <Link to="/login">Back to log in</Link>
      </div>
    )
  }
  return (
    <>
      <div className="page-head">
        <h1>Forgot your password?</h1>
        <p className="lead">Enter your email address, and we send you a link to choose a new one.</p>
      </div>
      <form className={styles.form} onSubmit={submit}>
        <label className="field">
          Email
          <input type="email" name="email" required maxLength={255} autoComplete="username" />
        </label>
        {forgot.isError && <Notice>{forgot.error.message}</Notice>}
        <button className="key primary" disabled={forgot.isPending}>
          {forgot.isPending ? 'Sending…' : 'Send link'}
        </button>
      </form>
    </>
  )
}
