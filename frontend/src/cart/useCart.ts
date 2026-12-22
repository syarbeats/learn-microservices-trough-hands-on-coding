import { createContext, useContext, type Dispatch } from 'react'
import type { CartAction, CartLine } from './cart'

interface Cart {
  lines: CartLine[]
  dispatch: Dispatch<CartAction>
}

export const CartContext = createContext<Cart | null>(null)

export function useCart() {
  const cart = useContext(CartContext)
  if (!cart) {
    throw new Error('useCart must be used inside <CartProvider>')
  }
  return { ...cart, count: cart.lines.reduce((sum, line) => sum + line.quantity, 0) }
}
