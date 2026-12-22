import type { FormEvent } from 'react'
import { Link, useLocation } from 'react-router'
import { useSignUp } from '../api/queries'
import { AccessPage } from '../components/AccessPage'
import { Notice } from '../components/Notice'
import { ResendVerification } from '../components/ResendVerification'
import styles from '../components/UserForm.module.css'

export function SignUpPage() {
  const signUp = useSignUp()
  const { state } = useLocation()

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    signUp.mutate({
      fullName: String(data.get('fullName')).trim(),
      email: String(data.get('email')).trim(),
      password: String(data.get('password')),
    })
  }

  if (signUp.isSuccess) {
    const { email } = signUp.data
    return (
      <div className="empty">
        <h1>Check your email</h1>
        <p className="lead">
          We sent a link to {email}. Open it to confirm your address, and then you can log in.
        </p>
        <ResendVerification email={email} />
      </div>
    )
  }

  return (
    <AccessPage
      title="Create an account"
      alternative={
        <>
          Already have an account?{' '}
          <Link to="/login" state={state}>
            Log in
          </Link>
        </>
      }
    >
      <form className={styles.form} onSubmit={submit}>
        <label className="field">
          Name
          <input name="fullName" required maxLength={255} pattern=".*\S.*" autoComplete="name" />
        </label>
        <label className="field">
          Email
          <input type="email" name="email" required maxLength={255} autoComplete="username" />
        </label>
        <label className="field">
          Password (at least 8 characters)
          <input
            type="password"
            name="password"
            required
            minLength={8}
            maxLength={128}
            autoComplete="new-password"
          />
        </label>
        {signUp.isError && <Notice>{signUp.error.message}</Notice>}
        <button className="key primary" disabled={signUp.isPending}>
          {signUp.isPending ? 'Creating account…' : 'Create account'}
        </button>
      </form>
    </AccessPage>
  )
}
