import { useEffect, useReducer, type ReactNode } from 'react'
import { cartReducer, loadCart, saveCart } from './cart'
import { CartContext } from './useCart'

export function CartProvider({ children }: { children: ReactNode }) {
  const [lines, dispatch] = useReducer(cartReducer, undefined, loadCart)

  useEffect(() => saveCart(lines), [lines])

  return <CartContext value={{ lines, dispatch }}>{children}</CartContext>
}
