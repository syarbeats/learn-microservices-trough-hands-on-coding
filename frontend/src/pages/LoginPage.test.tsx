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

test('signs up and is logged in right away', async () => {
  let sent: unknown
  server.use(
    http.post('/api/sign-up', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json(ana, { status: 201 })
    }),
    http.post('/api/login', openSession),
  )
  renderApp('/sign-up')

  await userEvent.type(await screen.findByLabelText('Name'), 'Ana Putri')
  await userEvent.type(screen.getByLabelText('Email'), 'ana@example.com')
  await userEvent.type(screen.getByLabelText(/^Password/), 'secret-123')
  await userEvent.click(screen.getByRole('button', { name: 'Create account' }))

  expect(await screen.findByRole('button', { name: 'Log out Ana Putri' })).toBeInTheDocument()
  expect(sent).toEqual({ fullName: 'Ana Putri', email: 'ana@example.com', password: 'secret-123' })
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
