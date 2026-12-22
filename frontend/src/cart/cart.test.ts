import { cartReducer, loadCart, saveCart } from './cart'

test('adding the same product again raises its quantity', () => {
  const once = cartReducer([], { type: 'add', productId: 1 })
  expect(cartReducer(once, { type: 'add', productId: 1 })).toEqual([{ productId: 1, quantity: 2 }])
})

test('changes and removes only the given product', () => {
  const lines = [
    { productId: 1, quantity: 1 },
    { productId: 2, quantity: 1 },
  ]
  expect(cartReducer(lines, { type: 'setQuantity', productId: 2, quantity: 5 })).toEqual([
    { productId: 1, quantity: 1 },
    { productId: 2, quantity: 5 },
  ])
  expect(cartReducer(lines, { type: 'remove', productId: 1 })).toEqual([{ productId: 2, quantity: 1 }])
})

test('survives a reload', () => {
  saveCart([{ productId: 1, quantity: 3 }])
  expect(loadCart()).toEqual([{ productId: 1, quantity: 3 }])
})

test('ignores damaged saved data', () => {
  localStorage.setItem('shop.cart', '{not json')
  expect(loadCart()).toEqual([])
  localStorage.setItem('shop.cart', '[null, {"productId":1}, {"productId":2,"quantity":1}]')
  expect(loadCart()).toEqual([{ productId: 2, quantity: 1 }])
})
