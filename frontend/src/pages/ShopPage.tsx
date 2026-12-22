import { useProducts, useStockLevels } from '../api/queries'
import type { Product } from '../api/types'
import { useCart } from '../cart/useCart'
import { Notice } from '../components/Notice'
import { ProductArt } from '../components/ProductArt'
import { formatMoney } from '../lib/format'
import { productType } from '../lib/sku'
import styles from './ShopPage.module.css'

const LOW_STOCK = 5
const WIDE_TYPES = ['KB', 'MN']

export function ShopPage() {
  const products = useProducts()
  const stock = useStockLevels()

  return (
    <>
      <div className="page-head">
        <h1>Everything for the top of your desk</h1>
      </div>
      {products.isPending && <p role="status">Loading products…</p>}
      {products.isError && (
        <Notice onRetry={() => void products.refetch()}>{products.error.message}</Notice>
      )}
      {products.data?.length === 0 && <p>Nothing for sale yet. Add a product on the Stock page.</p>}
      {products.data && products.data.length > 0 && (
        <ul className={styles.mat}>
          {products.data.map((product) => (
            <ProductItem
              key={product.id}
              product={product}
              // No row in inventory means none in stock; no answer from inventory means unknown.
              available={stock && (stock.get(product.id) ?? 0)}
            />
          ))}
        </ul>
      )}
    </>
  )
}

function ProductItem({ product, available }: { product: Product; available?: number }) {
  const { lines, dispatch } = useCart()
  const inCart = lines.find((line) => line.productId === product.id)?.quantity ?? 0
  const wide = WIDE_TYPES.includes(productType(product.sku))

  return (
    <li className={wide ? styles.wide : undefined}>
      <ProductArt sku={product.sku} className={styles.art} />
      <div className={styles.details}>
        <h2>{product.name}</h2>
        <p className={styles.price}>{formatMoney(product.price)}</p>
        <p className={styles.description}>{product.description}</p>
        <p className={styles.stock}>{stockText(available)}</p>
      </div>
      <button
        type="button"
        className="key primary"
        disabled={available === 0}
        onClick={() => dispatch({ type: 'add', productId: product.id })}
      >
        Add to cart <span className="visually-hidden">{product.name}</span>
        {inCart > 0 && <span className={styles.inCart}>{inCart} in cart</span>}
      </button>
    </li>
  )
}

function stockText(available?: number) {
  if (available === undefined) return null
  if (available === 0) return 'Sold out'
  return available <= LOW_STOCK ? `Only ${available} left` : 'In stock'
}
