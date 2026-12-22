import type {
  Message,
  NewProduct,
  Order,
  PlaceOrder,
  Product,
  StockItem,
  User,
  UserDetails,
} from './types'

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
  // The services explain a refusal as { error: "Unknown product 9" }. Spring's default error body also has an
  // "error" field, but it only repeats the HTTP status, so it is skipped.
  const body = await response.json().catch(() => null)
  if (typeof body?.error === 'string' && !('status' in body)) {
    return body.error
  }
  return 'The shop did not accept that. Check what you entered and try again.'
}

function sendJson(method: 'POST' | 'PUT', body: unknown): RequestInit {
  return {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }
}

export const api = {
  products: () => request<Product[]>('/products'),
  createProduct: (product: NewProduct) => request<Product>('/products', sendJson('POST', product)),

  stock: () => request<StockItem[]>('/inventory'),
  setStock: ({ productId, quantity }: StockItem) =>
    request<StockItem>(`/inventory/${productId}?quantity=${quantity}`, { method: 'PUT' }),

  orders: () => request<Order[]>('/orders'),
  order: (id: number) => request<Order>(`/orders/${id}`),
  placeOrder: (order: PlaceOrder) => request<Order>('/orders', sendJson('POST', order)),

  users: () => request<User[]>('/users'),
  user: (id: number) => request<User>(`/users/${id}`),
  createUser: (user: UserDetails) => request<User>('/users', sendJson('POST', user)),
  updateUser: ({ id, ...user }: UserDetails & { id: number }) =>
    request<User>(`/users/${id}`, sendJson('PUT', user)),
  setUserActive: ({ id, active }: { id: number; active: boolean }) =>
    request<User>(`/users/${id}/${active ? 'activate' : 'deactivate'}`, { method: 'POST' }),

  messages: () => request<Message[]>('/notifications'),
}
