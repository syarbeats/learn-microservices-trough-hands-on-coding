import {
  QueryClient,
  useMutation,
  useQuery,
  useQueryClient,
  type MutationFunction,
} from '@tanstack/react-query'
import { api, ApiError } from './client'
import type { Order, User } from './types'

const PENDING_POLL_MS = 1000
const LIST_POLL_MS = 5000

export function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 5000,
        // A 4xx won't change by asking again.
        retry: (failures, error) =>
          failures < 2 && !(error instanceof ApiError && error.status >= 400 && error.status < 500),
      },
    },
  })
}

/** The signed-in user, or null when nobody is. */
export function useMe() {
  return useQuery({ queryKey: ['me'], queryFn: api.me, staleTime: 60_000 })
}

export const useLogIn = () => useSessionChange(api.logIn)
/** Ends the sessions that were opened with the old password, which can include this one. */
export const useResetPassword = () => useSessionChange(api.resetPassword)

export const useSignUp = () => useMutation({ mutationFn: api.signUp })
export const useVerifyEmail = () => useMutation({ mutationFn: api.verifyEmail })
export const useResendVerification = () => useMutation({ mutationFn: api.resendVerification })
export const useForgotPassword = () => useMutation({ mutationFn: api.forgotPassword })

function useSessionChange<Variables>(mutationFn: MutationFunction<unknown, Variables>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn,
    // What the API answers depends on who asks, so nothing cached before is still right.
    onSuccess: () => queryClient.invalidateQueries(),
  })
}

export function useSignOut() {
  return useMutation({
    mutationFn: api.signOut,
    // A full page load also drops everything cached for this user.
    onSuccess: () => window.location.assign('/'),
  })
}

export function useProducts() {
  return useQuery({ queryKey: ['products'], queryFn: api.products, staleTime: 60_000 })
}

export function useStock() {
  return useQuery({ queryKey: ['stock'], queryFn: api.stock })
}

/** Stock levels by product id, or undefined while they are unknown. */
export function useStockLevels(): Map<number, number> | undefined {
  const { data } = useStock()
  return data && new Map(data.map((item) => [item.productId, item.quantity]))
}

export function useOrders() {
  return useQuery({
    queryKey: ['orders'],
    queryFn: api.orders,
    refetchInterval: ({ state }) =>
      state.data?.some(isPending) ? PENDING_POLL_MS : LIST_POLL_MS,
  })
}

/** Orders are decided asynchronously by inventory-service, so poll until the status settles. */
export function useOrder(id: number) {
  return useQuery({
    queryKey: ['orders', id],
    queryFn: () => api.order(id),
    refetchInterval: ({ state }) => (state.data && isPending(state.data) ? PENDING_POLL_MS : false),
  })
}

export function useMessages() {
  return useQuery({ queryKey: ['messages'], queryFn: api.messages, refetchInterval: LIST_POLL_MS })
}

export function usePlaceOrder() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: api.placeOrder,
    onSuccess: (order) => {
      queryClient.setQueryData(['orders', order.id], order)
      void queryClient.invalidateQueries({ queryKey: ['orders'], exact: true })
    },
  })
}

export function useSetStock() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: api.setStock,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['stock'] }),
  })
}

export function useCreateProduct() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: api.createProduct,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['products'] }),
  })
}

export function useUsers() {
  return useQuery({ queryKey: ['users'], queryFn: api.users })
}

export function useUser(id: number) {
  return useQuery({ queryKey: ['users', id], queryFn: () => api.user(id) })
}

export const useCreateUser = () => useUserMutation(api.createUser)
export const useUpdateUser = () => useUserMutation(api.updateUser)
export const useSetUserActive = () => useUserMutation(api.setUserActive)

/** Every change to a user answers with the new state of that user. */
function useUserMutation<Variables>(mutationFn: MutationFunction<User, Variables>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn,
    onSuccess: (user) => {
      queryClient.setQueryData(['users', user.id], user)
      return queryClient.invalidateQueries({ queryKey: ['users'], exact: true })
    },
  })
}

function isPending(order: Order) {
  return order.status === 'PENDING'
}
