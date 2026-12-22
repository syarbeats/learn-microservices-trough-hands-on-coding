import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { renderApp } from '../test/renderApp'
import { server, users } from '../test/server'

test('adds a user and shows it in the list', async () => {
  const list = [...users]
  let sent: unknown
  server.use(
    http.get('/api/users', () => HttpResponse.json(list)),
    http.post('/api/users', async ({ request }) => {
      sent = await request.json()
      const created = { ...users[1], ...(sent as object), id: 3 }
      list.push(created)
      return HttpResponse.json(created, { status: 201 })
    }),
  )
  renderApp('/users')
  expect(await screen.findByRole('link', { name: 'Shop Admin' })).toHaveAttribute('href', '/users/1')

  await userEvent.type(screen.getByLabelText('Name'), 'Cara Lim')
  await userEvent.type(screen.getByLabelText('Email'), 'cara@example.com')
  await userEvent.selectOptions(screen.getByLabelText('Role'), 'Admin')
  await userEvent.click(screen.getByRole('button', { name: 'Add user' }))

  expect(await screen.findByRole('link', { name: 'Cara Lim' })).toBeInTheDocument()
  expect(screen.getByRole('status')).toHaveTextContent('Added Cara Lim.')
  expect(screen.getByLabelText('Name')).toHaveValue('')
  expect(sent).toEqual({ fullName: 'Cara Lim', email: 'cara@example.com', role: 'ADMIN' })
})

test('keeps the form when the email is taken', async () => {
  server.use(
    http.post('/api/users', () =>
      HttpResponse.json({ error: 'Another user already has the email ana@example.com' }, { status: 409 }),
    ),
  )
  renderApp('/users')

  await userEvent.type(screen.getByLabelText('Name'), 'Other Ana')
  await userEvent.type(screen.getByLabelText('Email'), 'ana@example.com')
  await userEvent.click(screen.getByRole('button', { name: 'Add user' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('already has the email ana@example.com')
  expect(screen.getByLabelText('Name')).toHaveValue('Other Ana')
})
