import { useResendVerification } from '../api/queries'
import { Notice } from './Notice'

/** For someone who didn't get, or lost, the email that confirms their address. */
export function ResendVerification({ email }: { email: string }) {
  const resend = useResendVerification()

  if (resend.isSuccess) {
    return (
      <p role="status">
        If {email} still needs confirming, a link is on its way. Check your spam folder too.
      </p>
    )
  }
  return (
    <>
      {resend.isError && <Notice>{resend.error.message}</Notice>}
      <button
        type="button"
        className="key"
        disabled={resend.isPending}
        onClick={() => resend.mutate(email)}
      >
        {resend.isPending ? 'Sending…' : 'Send the link again'}
      </button>
    </>
  )
}
