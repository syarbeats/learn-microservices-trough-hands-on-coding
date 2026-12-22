import { http, HttpResponse } from 'msw'
import { server } from '../test/server'
import { api } from './client'

const anOrder = { items: [{ productId: 9, quantity: 1 }] }

test('passes on the reason order-service gives', async () => {
  server.use(
    http.post('/api/orders', () => HttpResponse.json({ error: 'Unknown product 9' }, { status: 400 })),
  )
  await expect(api.placeOrder(anOrder)).rejects.toMatchObject({
    status: 400,
    message: 'Unknown product 9',
  })
})

test('does not show the bare status text of a Spring error body', async () => {
  server.use(
    http.post('/api/orders', () =>
      HttpResponse.json({ status: 400, error: 'Bad Request', path: '/orders' }, { status: 400 }),
    ),
  )
  await expect(api.placeOrder(anOrder)).rejects.toThrow('Check what you entered')
})

test('explains a service that is not up yet', async () => {
  server.use(http.get('/api/products', () => new HttpResponse(null, { status: 503 })))
  await expect(api.products()).rejects.toMatchObject({
    status: 503,
    message: expect.stringContaining('not responding'),
  })
})

test('reports a network failure', async () => {
  server.use(http.get('/api/products', () => HttpResponse.error()))
  await expect(api.products()).rejects.toMatchObject({ status: 0 })
})

test('sends the CSRF token with changes', async () => {
  document.cookie = 'XSRF-TOKEN=abc-123'
  let token: string | null = null
  server.use(
    http.post('/api/orders', ({ request }) => {
      token = request.headers.get('X-XSRF-TOKEN')
      return HttpResponse.json({}, { status: 202 })
    }),
  )
  await api.placeOrder(anOrder)
  expect(token).toBe('abc-123')
})
