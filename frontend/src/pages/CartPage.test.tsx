import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { saveCart } from '../cart/cart'
import { renderApp } from '../test/renderApp'
import { order, server, users } from '../test/server'

test('places an order, empties the cart and shows the order', async () => {
  let sent: unknown
  server.use(
    http.post('/api/orders', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json(order, { status: 202 })
    }),
  )
  saveCart([{ productId: 4, quantity: 1 }])
  renderApp('/cart')

  await userEvent.click(await screen.findByRole('button', { name: 'One more Headset' }))
  expect(screen.getAllByText('$238.00')).toHaveLength(2) // line and cart total
  await userEvent.click(screen.getByRole('button', { name: 'Place order' }))

  expect(await screen.findByRole('heading', { name: 'Order #7' })).toBeInTheDocument()
  expect(sent).toEqual({ items: [{ productId: 4, quantity: 2 }] })
  expect(screen.getByRole('link', { name: 'Cart, 0 items' })).toBeInTheDocument()
})

test('keeps the cart when the order fails', async () => {
  server.use(http.post('/api/orders', () => new HttpResponse(null, { status: 503 })))
  saveCart([{ productId: 4, quantity: 1 }])
  renderApp('/cart')

  await userEvent.click(await screen.findByRole('button', { name: 'Place order' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('not responding')
  expect(screen.getByRole('heading', { name: 'Headset' })).toBeInTheDocument()
})

test('warns when there is less stock than ordered', async () => {
  saveCart([{ productId: 4, quantity: 5 }])
  renderApp('/cart')
  expect(await screen.findByText(/Only 2 left, so this order would be declined/)).toBeInTheDocument()
})

test('asks for login before ordering, and returns to the cart', async () => {
  server.use(http.get('/api/me', () => new HttpResponse(null, { status: 401 })))
  saveCart([{ productId: 4, quantity: 1 }])
  renderApp('/cart')
  const logIn = await screen.findByRole('link', { name: 'Log in to order' })
  expect(screen.queryByRole('button', { name: 'Place order' })).not.toBeInTheDocument()

  await userEvent.click(logIn)
  await userEvent.type(screen.getByLabelText('Email'), 'ana@example.com')
  await userEvent.type(screen.getByLabelText('Password'), 'secret-123')
  server.use(
    http.post('/api/login', () => {
      server.use(http.get('/api/me', () => HttpResponse.json(users[1])))
      return new HttpResponse(null, { status: 204 })
    }),
  )
  await userEvent.click(screen.getByRole('button', { name: 'Log in' }))
  expect(await screen.findByRole('button', { name: 'Place order' })).toBeEnabled()
})
