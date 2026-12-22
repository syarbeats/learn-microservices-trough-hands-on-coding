// JSON shapes returned by the services behind the gateway.

export interface Product {
  id: number
  sku: string
  name: string
  description: string | null
  price: number
}

export type NewProduct = Omit<Product, 'id'>

export interface StockItem {
  productId: number
  quantity: number
}

export type OrderStatus = 'PENDING' | 'CONFIRMED' | 'REJECTED'

export interface OrderLine {
  productId: number
  productName: string
  unitPrice: number
  quantity: number
}

export interface Order {
  id: number
  customerEmail: string
  status: OrderStatus
  statusReason: string | null
  total: number
  createdAt: string
  lines: OrderLine[]
}

export interface PlaceOrder {
  items: { productId: number; quantity: number }[]
}

export type UserRole = 'CUSTOMER' | 'ADMIN'
export type UserStatus = 'ACTIVE' | 'DEACTIVATED'

export interface User {
  id: number
  email: string
  fullName: string
  role: UserRole
  status: UserStatus
  createdAt: string
}

/** The signed-in user, from /api/me. */
export type Me = Omit<User, 'createdAt'>

export type UserDetails = Pick<User, 'email' | 'fullName' | 'role'>

export interface Credentials {
  email: string
  password: string
}

export type SignUp = Credentials & Pick<User, 'fullName'>

/** A new password, with the token from the emailed link that allows setting it. */
export interface NewPassword {
  token: string
  password: string
}

export interface Message {
  to: string
  subject: string
  body: string
  sentAt: string
}
