import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { renderApp } from '../test/renderApp'
import { server, users } from '../test/server'

const ana = users[1]

beforeEach(() => {
  server.use(http.get('/api/me', () => new HttpResponse(null, { status: 401 })))
})

/** From now on /api/me answers with Ana, as it does once the gateway has opened a session. */
function openSession() {
  server.use(http.get('/api/me', () => HttpResponse.json(ana)))
  return new HttpResponse(null, { status: 204 })
}

test('logs in with email and password', async () => {
  let sent: URLSearchParams | undefined
  server.use(
    http.post('/api/login', async ({ request }) => {
      sent = new URLSearchParams(await request.text())
      return openSession()
    }),
  )
  renderApp('/login')

  await userEvent.type(await screen.findByLabelText('Email'), 'ana@example.com')
  await userEvent.type(screen.getByLabelText('Password'), 'p&ss=word 1')
  await userEvent.click(screen.getByRole('button', { name: 'Log in' }))

  expect(await screen.findByRole('button', { name: 'Log out Ana Putri' })).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Log in' })).not.toBeInTheDocument()
  expect(Object.fromEntries(sent!)).toEqual({ username: 'ana@example.com', password: 'p&ss=word 1' })
})

test('says why login was refused', async () => {
  server.use(
    http.post('/api/login', () =>
      HttpResponse.json({ error: 'Wrong email or password.' }, { status: 401 }),
    ),
  )
  renderApp('/login')

  await userEvent.type(await screen.findByLabelText('Email'), 'ana@example.com')
  await userEvent.type(screen.getByLabelText('Password'), 'wrong')
  await userEvent.click(screen.getByRole('button', { name: 'Log in' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('Wrong email or password.')
  expect(screen.queryByRole('button', { name: 'Send the link again' })).not.toBeInTheDocument()
})

test('offers another link when the address is not confirmed yet', async () => {
  let resent: unknown
  server.use(
    http.post('/api/login', () =>
      HttpResponse.json(
        { error: 'Confirm your email address first.', code: 'EMAIL_NOT_VERIFIED' },
        { status: 401 },
      ),
    ),
    http.post('/api/verify-email/resend', async ({ request }) => {
      resent = await request.json()
      return new HttpResponse(null, { status: 202 })
    }),
  )
  renderApp('/login')

  await userEvent.type(await screen.findByLabelText('Email'), 'ana@example.com')
  await userEvent.type(screen.getByLabelText('Password'), 'secret-123')
  await userEvent.click(screen.getByRole('button', { name: 'Log in' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Confirm your email address first.')

  await userEvent.click(screen.getByRole('button', { name: 'Send the link again' }))
  expect(await screen.findByText(/a link is on its way/)).toBeInTheDocument()
  expect(resent).toEqual({ email: 'ana@example.com' })
})

test('offers Google and sign-up as well', async () => {
  renderApp('/login')
  expect(await screen.findByRole('link', { name: 'Continue with Google' })).toHaveAttribute(
    'href',
    '/oauth2/authorization/google',
  )
  await userEvent.click(screen.getByRole('link', { name: 'Create an account' }))
  expect(screen.getByRole('heading', { name: 'Create an account' })).toBeInTheDocument()
})

test('signs up, and asks to confirm the address before logging in', async () => {
  let sent: unknown
  let resent: unknown
  server.use(
    http.post('/api/sign-up', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json(ana, { status: 201 })
    }),
    http.post('/api/verify-email/resend', async ({ request }) => {
      resent = await request.json()
      return new HttpResponse(null, { status: 202 })
    }),
  )
  renderApp('/sign-up')

  await userEvent.type(await screen.findByLabelText('Name'), 'Ana Putri')
  await userEvent.type(screen.getByLabelText('Email'), 'ana@example.com')
  await userEvent.type(screen.getByLabelText(/^Password/), 'secret-123')
  await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

  expect(await screen.findByRole('heading', { name: 'Check your email' })).toBeInTheDocument()
  expect(screen.getByText(/We sent a link to ana@example.com/)).toBeInTheDocument()
  expect(sent).toEqual({ fullName: 'Ana Putri', email: 'ana@example.com', password: 'secret-123' })

  await userEvent.click(screen.getByRole('button', { name: 'Send the link again' }))
  expect(await screen.findByText(/a link is on its way/)).toBeInTheDocument()
  expect(resent).toEqual({ email: 'ana@example.com' })
})

test('says so when the email is taken', async () => {
  const error = 'There is already an account with this email. Log in instead.'
  server.use(http.post('/api/sign-up', () => HttpResponse.json({ error }, { status: 409 })))
  renderApp('/sign-up')

  await userEvent.type(await screen.findByLabelText('Name'), 'Ana Putri')
  await userEvent.type(screen.getByLabelText('Email'), 'ana@example.com')
  await userEvent.type(screen.getByLabelText(/^Password/), 'secret-123')
  await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

  expect(await screen.findByRole('alert')).toHaveTextContent(error)
})
