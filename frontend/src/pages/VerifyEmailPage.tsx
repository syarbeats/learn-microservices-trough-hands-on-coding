import { Link, useLocation } from 'react-router'
import { useVerifyEmail } from '../api/queries'
import { Notice } from '../components/Notice'

/** Where the link in the verification email leads: /verify-email#token */
export function VerifyEmailPage() {
  const verify = useVerifyEmail()
  const token = useLocation().hash.slice(1)

  if (verify.isSuccess) {
    return (
      <div className="empty">
        <h1>Email address confirmed</h1>
        <Link to="/login" className="key primary">
          Log in
        </Link>
      </div>
    )
  }
  // A button, and not right away, because some mail scanners open every link they see.
  return (
    <div className="empty">
      <h1>Confirm your email address</h1>
      <p className="lead">This finishes your sign-up. If you did not sign up, close this page.</p>
      {verify.isError && (
        <Notice>
          {verify.error.message} <Link to="/login">Log in</Link> to have one sent.
        </Notice>
      )}
      <button
        type="button"
        className="key primary"
        disabled={verify.isPending || !token}
        onClick={() => verify.mutate(token)}
      >
        {verify.isPending ? 'Confirming…' : 'Confirm'}
      </button>
      {!token && <Notice>This link is incomplete. Copy all of it from the email.</Notice>}
    </div>
  )
}
