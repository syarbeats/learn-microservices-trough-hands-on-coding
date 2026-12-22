import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { renderApp } from '../test/renderApp'
import { server } from '../test/server'

const expired = 'This link has expired or was already used. Ask for a new one.'

beforeEach(() => {
  server.use(http.get('/api/me', () => new HttpResponse(null, { status: 401 })))
})

/** Answers with this status, and records what was sent. */
function answer(path: string, status: number, error?: string) {
  const sent: unknown[] = []
  server.use(
    http.post(path, async ({ request }) => {
      sent.push(await request.json())
      return error ? HttpResponse.json({ error }, { status }) : new HttpResponse(null, { status })
    }),
  )
  return sent
}

test('confirms the address only after a click', async () => {
  const sent = answer('/api/verify-email', 204)
  renderApp('/verify-email#abc_-123')

  const confirm = await screen.findByRole('button', { name: 'Confirm' })
  expect(sent).toEqual([])
  await userEvent.click(confirm)

  expect(await screen.findByRole('heading', { name: 'Email address confirmed' })).toBeInTheDocument()
  expect(sent).toEqual([{ token: 'abc_-123' }])
})

test('says when the confirmation link no longer works', async () => {
  answer('/api/verify-email', 400, expired)
  renderApp('/verify-email#abc')
  await userEvent.click(await screen.findByRole('button', { name: 'Confirm' }))
  expect(await screen.findByRole('alert')).toHaveTextContent(expired)
})

test('sends a link to someone who forgot their password', async () => {
  const sent = answer('/api/forgot-password', 202)
  renderApp('/login')

  await userEvent.click(await screen.findByRole('link', { name: 'Forgot your password?' }))
  await userEvent.type(screen.getByLabelText('Email'), 'ana@example.com')
  await userEvent.click(screen.getByRole('button', { name: 'Send link' }))

  expect(await screen.findByText(/If ana@example.com has an account/)).toBeInTheDocument()
  expect(sent).toEqual([{ email: 'ana@example.com' }])
})

test('sets a new password', async () => {
  const sent = answer('/api/reset-password', 204)
  renderApp('/reset-password#abc_-123')

  await userEvent.type(await screen.findByLabelText(/^New password/), 'new-secret-1')
  await userEvent.click(screen.getByRole('button', { name: 'Save password' }))

  expect(await screen.findByRole('heading', { name: 'Password changed' })).toBeInTheDocument()
  expect(sent).toEqual([{ token: 'abc_-123', password: 'new-secret-1' }])
})

test('offers a new link when the reset link no longer works', async () => {
  answer('/api/reset-password', 400, expired)
  renderApp('/reset-password#abc')
  await userEvent.type(await screen.findByLabelText(/^New password/), 'new-secret-1')
  await userEvent.click(screen.getByRole('button', { name: 'Save password' }))

  expect(await screen.findByRole('alert')).toHaveTextContent(expired)
  await userEvent.click(screen.getByRole('link', { name: 'Send a new link' }))
  expect(screen.getByRole('heading', { name: 'Forgot your password?' })).toBeInTheDocument()
})

test('says when a link was cut off', async () => {
  renderApp('/reset-password')
  expect(await screen.findByRole('alert')).toHaveTextContent('This link is incomplete')
})
