import { Link, NavLink, Outlet } from 'react-router'
import { useCart } from '../cart/useCart'
import styles from './Layout.module.css'

export function Layout() {
  const { count } = useCart()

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
          <NavLink to="/orders">Orders</NavLink>
          <NavLink to="/stock">Stock</NavLink>
          <NavLink to="/users">Users</NavLink>
          <NavLink to="/messages">Messages</NavLink>
        </nav>
        <Link to="/cart" className={`key ${styles.cart}`} aria-label={`Cart, ${count} items`}>
          Cart <span className={styles.count}>{count}</span>
        </Link>
      </header>
      <main id="main" tabIndex={-1}>
        <Outlet />
      </main>
    </>
  )
}
