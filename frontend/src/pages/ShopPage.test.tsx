import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { renderApp } from '../test/renderApp'
import { products, server } from '../test/server'

test('lists products with price and stock', async () => {
  renderApp()
  expect(await screen.findByRole('heading', { name: 'Mechanical Keyboard' })).toBeInTheDocument()
  expect(screen.getByText('$89.90')).toBeInTheDocument()
  expect(await screen.findByText('Only 2 left')).toBeInTheDocument()
})

test('adds a product to the cart', async () => {
  renderApp()
  await userEvent.click(await screen.findByRole('button', { name: 'Add to cart Headset' }))
  expect(screen.getByRole('link', { name: 'Cart, 1 items' })).toBeInTheDocument()
})

test('a product without stock cannot be added', async () => {
  server.use(http.get('/api/inventory', () => HttpResponse.json([])))
  renderApp()
  expect(await screen.findAllByText('Sold out')).toHaveLength(products.length)
  expect(screen.getByRole('button', { name: 'Add to cart Headset' })).toBeDisabled()
})

test('still sells when inventory-service is down', async () => {
  server.use(http.get('/api/inventory', () => new HttpResponse(null, { status: 503 })))
  renderApp()
  expect(await screen.findByRole('button', { name: 'Add to cart Headset' })).toBeEnabled()
})

test('offers a retry when the catalog cannot be loaded', async () => {
  server.use(http.get('/api/products', () => new HttpResponse(null, { status: 503 }), { once: true }))
  renderApp()
  await userEvent.click(await screen.findByRole('button', { name: 'Try again' }))
  expect(await screen.findByRole('heading', { name: 'Headset' })).toBeInTheDocument()
})
