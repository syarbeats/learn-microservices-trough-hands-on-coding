import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { useMe, usePlaceOrder, useProducts, useStockLevels } from '../api/queries'
import { useCart } from '../cart/useCart'
import { Notice } from '../components/Notice'
import { formatMoney } from '../lib/format'
import styles from './CartPage.module.css'

export function CartPage() {
  const { lines, dispatch } = useCart()
  const products = useProducts()
  const stock = useStockLevels()
  const { data: me } = useMe()
  const placeOrder = usePlaceOrder()
  const navigate = useNavigate()

  if (lines.length === 0) {
    return (
      <div className="empty">
        <h1>Your cart is empty</h1>
        <Link to="/" className="key primary">
          Browse the shop
        </Link>
      </div>
    )
  }
  if (products.isPending) {
    return <p role="status">Loading your cart…</p>
  }
  if (products.isError) {
    return <Notice onRetry={() => void products.refetch()}>{products.error.message}</Notice>
  }

  const items = lines.map((line) => ({
    ...line,
    product: products.data.find((product) => product.id === line.productId),
    available: stock && (stock.get(line.productId) ?? 0),
  }))
  const total = items.reduce((sum, item) => sum + (item.product?.price ?? 0) * item.quantity, 0)
  const hasUnknown = items.some((item) => !item.product)

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    placeOrder.mutate(
      { items: lines },
      {
        onSuccess: (order) => {
          dispatch({ type: 'clear' })
          void navigate(`/orders/${order.id}`)
        },
      },
    )
  }

  return (
    <>
      <div className="page-head">
        <h1>Cart</h1>
      </div>
      <div className={styles.layout}>
        <ul className={styles.items}>
          {items.map(({ product, productId, quantity, available }) => {
            const name = product?.name ?? `Product ${productId}`
            return (
              <li key={productId}>
                <div>
                  <h2>{name}</h2>
                  {product ? (
                    <p className="soft">{formatMoney(product.price)} each</p>
                  ) : (
                    <p className={styles.warning}>No longer sold. Remove it to continue.</p>
                  )}
                  {product && available !== undefined && quantity > available && (
                    <p className={styles.warning}>
                      {available === 0 ? 'Sold out' : `Only ${available} left`}, so this order would be
                      declined.
                    </p>
                  )}
                </div>
                <div className={styles.quantity}>
                  <button
                    type="button"
                    className="key"
                    aria-label={`One less ${name}`}
                    disabled={quantity === 1}
                    onClick={() => dispatch({ type: 'setQuantity', productId, quantity: quantity - 1 })}
                  >
                    −
                  </button>
                  <output aria-label={`Quantity of ${name}`}>{quantity}</output>
                  <button
                    type="button"
                    className="key"
                    aria-label={`One more ${name}`}
                    onClick={() => dispatch({ type: 'setQuantity', productId, quantity: quantity + 1 })}
                  >
                    +
                  </button>
                </div>
                <p className={styles.lineTotal}>{product && formatMoney(product.price * quantity)}</p>
                <button
                  type="button"
                  className="link-button"
                  onClick={() => dispatch({ type: 'remove', productId })}
                >
                  Remove <span className="visually-hidden">{name}</span>
                </button>
              </li>
            )
          })}
        </ul>

        <form className={styles.checkout} onSubmit={submit}>
          <p className={styles.total}>
            <span>Total</span> <strong>{formatMoney(total)}</strong>
          </p>
          {me && (
            <p className="soft">We email {me.email} as soon as your order is confirmed or declined.</p>
          )}
          {placeOrder.isError && <Notice>{placeOrder.error.message}</Notice>}
          {me === null ? (
            <a href="/oauth2/authorization/google" className="key primary">
              Sign in with Google to order
            </a>
          ) : (
            <button className="key primary" disabled={!me || placeOrder.isPending || hasUnknown}>
              {placeOrder.isPending ? 'Placing order…' : 'Place order'}
            </button>
          )}
        </form>
      </div>
    </>
  )
}
