import { screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { renderApp } from '../test/renderApp'
import { order, server } from '../test/server'

test('follows a pending order until it is confirmed', async () => {
  server.use(
    http.get('/api/orders/7', () => HttpResponse.json(order), { once: true }),
    http.get('/api/orders/7', () => HttpResponse.json({ ...order, status: 'CONFIRMED' })),
  )
  renderApp('/orders/7')
  expect(await screen.findByRole('heading', { name: 'Checking stock' })).toBeInTheDocument()
  expect(
    await screen.findByRole('heading', { name: 'Confirmed' }, { timeout: 3000 }),
  ).toBeInTheDocument()
})

test('names the product that ran out', async () => {
  server.use(
    http.get('/api/orders/7', () =>
      HttpResponse.json({
        ...order,
        status: 'REJECTED',
        statusReason: 'Insufficient stock for product 4',
      }),
    ),
  )
  renderApp('/orders/7')
  expect(await screen.findByText(/not enough stock for 2 × Headset/)).toBeInTheDocument()
})

test('says so when the order does not exist', async () => {
  server.use(http.get('/api/orders/99', () => new HttpResponse(null, { status: 404 })))
  renderApp('/orders/99')
  expect(await screen.findByRole('heading', { name: 'There is no order #99' })).toBeInTheDocument()
})
