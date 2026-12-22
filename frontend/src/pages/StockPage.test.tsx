import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { renderApp } from '../test/renderApp'
import { server, stock } from '../test/server'

test('saves a new stock level', async () => {
  let headsets = 2
  server.use(
    http.get('/api/inventory', () =>
      HttpResponse.json([stock[0], { productId: 4, quantity: headsets }]),
    ),
    http.put('/api/inventory/4', ({ request }) => {
      headsets = Number(new URL(request.url).searchParams.get('quantity'))
      return HttpResponse.json({ productId: 4, quantity: headsets })
    }),
  )
  renderApp('/stock')

  const input = await screen.findByLabelText('Headset in stock')
  await userEvent.clear(input)
  await userEvent.type(input, '12')
  await userEvent.click(screen.getByRole('button', { name: 'Save Headset stock' }))

  await waitFor(() => expect(headsets).toBe(12))
  await waitFor(() => expect(screen.getByLabelText('Headset in stock')).toHaveValue(12))
  await waitFor(() => expect(screen.getByRole('button', { name: 'Save Headset stock' })).toBeDisabled())
})

test('adds a product', async () => {
  let sent: unknown
  server.use(
    http.post('/api/products', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json({ id: 5, ...(sent as object) }, { status: 201 })
    }),
  )
  renderApp('/stock')

  await userEvent.type(screen.getByLabelText('Name'), 'Desk Lamp')
  await userEvent.type(screen.getByLabelText('SKU'), 'lm-005')
  await userEvent.type(screen.getByLabelText('Price in USD'), '45.50')
  await userEvent.click(screen.getByRole('button', { name: 'Add product' }))

  expect(await screen.findByText(/Added Desk Lamp/)).toBeInTheDocument()
  expect(sent).toEqual({ sku: 'LM-005', name: 'Desk Lamp', description: null, price: 45.5 })
})

test('refuses a SKU that is already used', async () => {
  renderApp('/stock')
  await screen.findByLabelText('Headset in stock')

  await userEvent.type(screen.getByLabelText('Name'), 'Another headset')
  await userEvent.type(screen.getByLabelText('SKU'), 'hs-004')
  await userEvent.type(screen.getByLabelText('Price in USD'), '10')
  await userEvent.click(screen.getByRole('button', { name: 'Add product' }))

  // A POST would fail the test: the fake gateway has no handler for it.
  expect(await screen.findByRole('alert')).toHaveTextContent('Headset already has the SKU HS-004')
})
