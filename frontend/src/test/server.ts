import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import type { Order, Product, StockItem } from '../api/types'

export const products: Product[] = [
  { id: 1, sku: 'KB-001', name: 'Mechanical Keyboard', description: '87-key', price: 89.9 },
  { id: 4, sku: 'HS-004', name: 'Headset', description: 'Noise cancelling', price: 119 },
]

export const stock: StockItem[] = [
  { productId: 1, quantity: 50 },
  { productId: 4, quantity: 2 },
]

export const order: Order = {
  id: 7,
  customerEmail: 'ana@example.com',
  status: 'PENDING',
  statusReason: null,
  total: 238,
  createdAt: '2026-12-22T08:00:00Z',
  lines: [{ productId: 4, productName: 'Headset', unitPrice: 119, quantity: 2 }],
}

/** Stands in for the gateway. Tests override single routes with server.use(...). */
export const server = setupServer(
  http.get('/api/products', () => HttpResponse.json(products)),
  http.get('/api/inventory', () => HttpResponse.json(stock)),
  http.get('/api/orders', () => HttpResponse.json([order])),
  http.get('/api/orders/:id', () => HttpResponse.json(order)),
)
