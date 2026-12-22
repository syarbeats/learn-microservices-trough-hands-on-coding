import type {
  Credentials,
  Me,
  Message,
  NewPassword,
  NewProduct,
  Order,
  PlaceOrder,
  Product,
  SignUp,
  StockItem,
  User,
  UserDetails,
} from './types'

export class ApiError extends Error {
  readonly status: number
  /** Names the reason, where the frontend has to act on it. */
  readonly code?: string

  constructor(status: number, message: string, code?: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await send(`/api${path}`, init)
  return response.json() as Promise<T>
}

/** Changes need the CSRF token, which the gateway hands out in a cookie. */
async function send(url: string, init: RequestInit = {}): Promise<Response> {
  const headers = new Headers(init.headers)
  const token = /(?:^|; )XSRF-TOKEN=([^;]*)/.exec(document.cookie)?.[1]
  if (token && init.method) {
    headers.set('X-XSRF-TOKEN', token)
  }
  let response: Response
  try {
    response = await fetch(url, { ...init, headers })
  } catch {
    throw new ApiError(0, 'Could not reach the shop. Check your connection and try again.')
  }
  if (!response.ok) {
    const body = await response.json().catch(() => null)
    throw new ApiError(response.status, errorMessage(response.status, body), body?.code)
  }
  return response
}

function errorMessage(status: number, body: { error?: unknown } | null): string {
  if (status >= 500) {
    return 'This part of the shop is not responding. If it was just started, give it half a minute and try again.'
  }
  if (status === 403) {
    return 'Your account is not allowed to do that.'
  }
  if (status === 404) {
    return 'Not found.'
  }
  // The services explain a refusal as { error: "Unknown product 9" }. Spring's default error body also has an
  // "error" field, but it only repeats the HTTP status, so it is skipped.
  if (typeof body?.error === 'string' && !('status' in body)) {
    return body.error
  }
  if (status === 401) {
    return 'Log in to continue.'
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
  /** The signed-in user, or null. */
  me: () =>
    request<Me>('/me').catch((error: unknown) => {
      if (error instanceof ApiError && error.status === 401) return null
      throw error
    }),
  signUp: (details: SignUp) => request<User>('/sign-up', sendJson('POST', details)),
  verifyEmail: (token: string) => send('/api/verify-email', sendJson('POST', { token })),
  resendVerification: (email: string) => send('/api/verify-email/resend', sendJson('POST', { email })),
  forgotPassword: (email: string) => send('/api/forgot-password', sendJson('POST', { email })),
  resetPassword: (details: NewPassword) => send('/api/reset-password', sendJson('POST', details)),
  /** Opens a session, kept in a cookie. The gateway expects a form here, not JSON. */
  logIn: ({ email, password }: Credentials) =>
    send('/api/login', { method: 'POST', body: new URLSearchParams({ username: email, password }) }),
  signOut: () => send('/logout', { method: 'POST' }),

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
