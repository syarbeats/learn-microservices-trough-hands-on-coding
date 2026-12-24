export interface CartLine {
  productId: number
  quantity: number
}

export type CartAction =
  | { type: 'add'; productId: number }
  | { type: 'setQuantity'; productId: number; quantity: number }
  | { type: 'remove'; productId: number }
  | { type: 'clear' }

export function cartReducer(lines: CartLine[], action: CartAction): CartLine[] {
  switch (action.type) {
    case 'add':
      return lines.some((line) => line.productId === action.productId)
        ? lines.map((line) =>
            line.productId === action.productId ? { ...line, quantity: line.quantity + 1 } : line,
          )
        : [...lines, { productId: action.productId, quantity: 1 }]
    case 'setQuantity':
      return lines.map((line) =>
        line.productId === action.productId ? { ...line, quantity: action.quantity } : line,
      )
    case 'remove':
      return lines.filter((line) => line.productId !== action.productId)
    case 'clear':
      return []
  }
}

const STORAGE_KEY = 'shop.cart'

/** Prices are not stored: they always come from the catalog, and order-service has the final say. */
export function loadCart(): CartLine[] {
  try {
    // owasp-ignore-next-line A08:2021-001 -- plain data, and readLines checks every value
    const saved: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '[]')
    return Array.isArray(saved) ? readLines(saved) : []
  } catch {
    return []
  }
}

export function saveCart(lines: CartLine[]) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(lines))
  } catch {
    // Storage can be blocked or full. The cart then lasts until the page is closed.
  }
}

/** Anything on this origin can write to the storage, so take over only the two numbers we expect, once per product. */
function readLines(saved: unknown[]): CartLine[] {
  const lines = new Map<number, CartLine>()
  for (const value of saved) {
    if (isCartLine(value) && !lines.has(value.productId)) {
      lines.set(value.productId, { productId: value.productId, quantity: value.quantity })
    }
  }
  return [...lines.values()]
}

function isCartLine(value: unknown): value is CartLine {
  const line = value as CartLine | null
  return isPositiveInteger(line?.productId) && isPositiveInteger(line?.quantity)
}

const isPositiveInteger = (value: unknown) => Number.isSafeInteger(value) && (value as number) > 0
