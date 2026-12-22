import { Link, NavLink, Outlet, useSearchParams } from 'react-router'
import { useMe, useSignOut } from '../api/queries'
import { useCart } from '../cart/useCart'
import { Notice } from './Notice'
import styles from './Layout.module.css'

export function Layout() {
  const { count } = useCart()
  const { data: me } = useMe()
  const signOut = useSignOut()
  const signInFailed = useSearchParams()[0].get('signin') === 'failed'
  const isAdmin = me?.role === 'ADMIN'

  return (
    <>
      <a className="skip-link" href="#main">
        Skip to content
      </a>
      <header className={styles.header}>
        <Link to="/" className={styles.brand}>
          Deskside
        </Link>
        <nav className={styles.nav} aria-label="Main">
          <NavLink to="/" end>
            Shop
          </NavLink>
          {me && <NavLink to="/orders">Orders</NavLink>}
          {isAdmin && (
            <>
              <NavLink to="/stock">Stock</NavLink>
              <NavLink to="/users">Users</NavLink>
              <NavLink to="/messages">Messages</NavLink>
            </>
          )}
        </nav>
        {me && (
          <button type="button" className="link-button" onClick={() => signOut.mutate()}>
            Sign out {me.fullName}
          </button>
        )}
        {/* A plain link, not a router Link: the browser has to leave the app to reach Google. */}
        {me === null && <a href="/oauth2/authorization/google">Sign in with Google</a>}
        <Link to="/cart" className={`key ${styles.cart}`} aria-label={`Cart, ${count} items`}>
          Cart <span className={styles.count}>{count}</span>
        </Link>
      </header>
      <main id="main" tabIndex={-1}>
        {signInFailed && !me && <Notice>Google sign-in did not work. Try again, or ask an admin.</Notice>}
        <Outlet />
      </main>
    </>
  )
}
