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
    const saved: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '[]')
    return Array.isArray(saved) ? saved.filter(isCartLine) : []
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

function isCartLine(value: unknown): value is CartLine {
  const line = value as CartLine | null
  return Number.isInteger(line?.productId) && Number.isInteger(line?.quantity) && line!.quantity > 0
}
