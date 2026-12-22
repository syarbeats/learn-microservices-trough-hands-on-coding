import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { useMe } from '../api/queries'
import styles from './AccessPage.module.css'

interface Props {
  title: string
  /** The form for email and password. */
  children: ReactNode
  /** The way to the other page: from login to sign-up, or back. */
  alternative: ReactNode
}

/** What the login and sign-up pages share. Leaves for the page the visitor came from once signed in. */
export function AccessPage({ title, children, alternative }: Props) {
  const { data: me } = useMe()
  const from: unknown = useLocation().state?.from

  if (me) {
    return <Navigate to={typeof from === 'string' ? from : '/'} replace />
  }
  return (
    <>
      <div className="page-head">
        <h1>{title}</h1>
      </div>
      {children}
      <div className={styles.google}>
        {/* A plain link, not a router Link: the browser has to leave the app to reach Google. */}
        <a href="/oauth2/authorization/google" className="key">
          Continue with Google
        </a>
        <p>{alternative}</p>
      </div>
    </>
  )
}
