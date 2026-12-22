import type { FormEvent } from 'react'
import { Link, useLocation } from 'react-router'
import { useLogIn } from '../api/queries'
import { AccessPage } from '../components/AccessPage'
import { Notice } from '../components/Notice'
import styles from '../components/UserForm.module.css'

export function LoginPage() {
  const logIn = useLogIn()
  const { state } = useLocation()

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    logIn.mutate({
      email: String(data.get('email')).trim(),
      password: String(data.get('password')),
    })
  }

  return (
    <AccessPage
      title="Log in"
      alternative={
        <>
          New here?{' '}
          <Link to="/sign-up" state={state}>
            Create an account
          </Link>
        </>
      }
    >
      <form className={styles.form} onSubmit={submit}>
        <label className="field">
          Email
          <input type="email" name="email" required maxLength={255} autoComplete="username" />
        </label>
        <label className="field">
          Password
          <input
            type="password"
            name="password"
            required
            maxLength={128}
            autoComplete="current-password"
          />
        </label>
        {logIn.isError && <Notice>{logIn.error.message}</Notice>}
        <button className="key primary" disabled={logIn.isPending}>
          {logIn.isPending ? 'Logging in…' : 'Log in'}
        </button>
      </form>
    </AccessPage>
  )
}
