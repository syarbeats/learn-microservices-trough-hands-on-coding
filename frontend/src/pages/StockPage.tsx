import { useState, type FormEvent } from 'react'
import { useCreateProduct, useProducts, useSetStock, useStock } from '../api/queries'
import type { Product } from '../api/types'
import { Notice } from '../components/Notice'
import { formatMoney } from '../lib/format'
import styles from './StockPage.module.css'

export function StockPage() {
  const products = useProducts()
  const stock = useStock()
  const failed = [products, stock].find((query) => query.isError)

  return (
    <>
      <div className="page-head">
        <h1>Stock</h1>
        <p className="lead">Orders are confirmed only while every item in them is in stock.</p>
      </div>
      {failed ? (
        <Notice onRetry={() => void failed.refetch()}>{failed.error?.message}</Notice>
      ) : !products.data || !stock.data ? (
        <p role="status">Loading stock…</p>
      ) : (
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th scope="col">Product</th>
                <th scope="col" className="wide-only">SKU</th>
                <th scope="col" className="number wide-only">
                  Price
                </th>
                <th scope="col">In stock</th>
              </tr>
            </thead>
            <tbody>
              {products.data.map((product) => {
                const quantity =
                  stock.data.find((item) => item.productId === product.id)?.quantity ?? 0
                return (
                  <tr key={product.id}>
                    <td>{product.name}</td>
                    <td className="wide-only">{product.sku}</td>
                    <td className="number wide-only">{formatMoney(product.price)}</td>
                    <td>
                      <StockForm key={quantity} product={product} quantity={quantity} />
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
      <AddProduct existing={products.data ?? []} />
    </>
  )
}

function StockForm({ product, quantity }: { product: Product; quantity: number }) {
  const [value, setValue] = useState(String(quantity))
  const setStock = useSetStock()

  function submit(event: FormEvent) {
    event.preventDefault()
    setStock.mutate({ productId: product.id, quantity: Number(value) })
  }

  return (
    <form className={styles.stockForm} onSubmit={submit}>
      <input
        type="number"
        min="0"
        max="1000000"
        required
        aria-label={`${product.name} in stock`}
        value={value}
        onChange={(event) => setValue(event.target.value)}
      />
      <button className="key" disabled={value === String(quantity) || setStock.isPending}>
        Save <span className="visually-hidden">{product.name} stock</span>
      </button>
      {setStock.isError && (
        <p className={styles.error} role="alert">
          Not saved. {setStock.error.message}
        </p>
      )}
    </form>
  )
}

function AddProduct({ existing }: { existing: Product[] }) {
  const createProduct = useCreateProduct()
  const [duplicate, setDuplicate] = useState<Product>()

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    const text = (name: string) => String(data.get(name)).trim()
    const sku = text('sku').toUpperCase()

    // product-service answers a duplicate SKU with a plain 500, so catch it here.
    const taken = existing.find((product) => product.sku.toUpperCase() === sku)
    setDuplicate(taken)
    if (taken) {
      createProduct.reset()
      return
    }
    createProduct.mutate(
      {
        sku,
        name: text('name'),
        description: text('description') || null,
        price: Number(text('price')),
      },
      { onSuccess: () => form.reset() },
    )
  }

  return (
    <form className={styles.addProduct} onSubmit={submit}>
      <h2>Add a product</h2>
      <label className="field">
        Name
        <input name="name" required maxLength={255} pattern=".*\S.*" />
      </label>
      <label className="field">
        SKU
        <input name="sku" required maxLength={255} pattern=".*\S.*" placeholder="KB-005" />
      </label>
      <label className="field">
        Price in USD
        <input name="price" type="number" min="0.01" max="9999999999.99" step="0.01" required />
      </label>
      <label className="field">
        Description (optional)
        <input name="description" maxLength={255} />
      </label>
      {duplicate && (
        <Notice>
          {duplicate.name} already has the SKU {duplicate.sku}. Choose another one.
        </Notice>
      )}
      {createProduct.isError && <Notice>{createProduct.error.message}</Notice>}
      {createProduct.isSuccess && (
        <p role="status">Added {createProduct.data.name}. Set its stock above to start selling it.</p>
      )}
      <button className="key primary" disabled={createProduct.isPending}>
        Add product
      </button>
    </form>
  )
}
