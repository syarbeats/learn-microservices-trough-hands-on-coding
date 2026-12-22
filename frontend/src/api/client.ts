import type { Message, NewProduct, Order, PlaceOrder, Product, StockItem } from './types'

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(`/api${path}`, init)
  } catch {
    throw new ApiError(0, 'Could not reach the shop. Check your connection and try again.')
  }
  if (!response.ok) {
    throw new ApiError(response.status, await errorMessage(response))
  }
  return response.json() as Promise<T>
}

async function errorMessage(response: Response): Promise<string> {
  if (response.status >= 500) {
    return 'This part of the shop is not responding. If it was just started, give it half a minute and try again.'
  }
  if (response.status === 404) {
    return 'Not found.'
  }
  // order-service answers { error: "Unknown product 9" }. Spring's default error body also has an
  // "error" field, but it only repeats the HTTP status, so it is skipped.
  const body = await response.json().catch(() => null)
  if (typeof body?.error === 'string' && !('status' in body)) {
    return body.error
  }
  return 'The shop did not accept that. Check what you entered and try again.'
}

function postJson(body: unknown): RequestInit {
  return {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }
}

export const api = {
  products: () => request<Product[]>('/products'),
  createProduct: (product: NewProduct) => request<Product>('/products', postJson(product)),

  stock: () => request<StockItem[]>('/inventory'),
  setStock: ({ productId, quantity }: StockItem) =>
    request<StockItem>(`/inventory/${productId}?quantity=${quantity}`, { method: 'PUT' }),

  orders: () => request<Order[]>('/orders'),
  order: (id: number) => request<Order>(`/orders/${id}`),
  placeOrder: (order: PlaceOrder) => request<Order>('/orders', postJson(order)),

  messages: () => request<Message[]>('/notifications'),
}
