import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { renderApp } from '../test/renderApp'
import { server, users } from '../test/server'

const [, ana] = users

test('changes the details of a user', async () => {
  let sent: unknown
  server.use(
    http.put('/api/users/2', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json({ ...ana, ...(sent as object) })
    }),
  )
  renderApp('/users/2')

  const name = await screen.findByLabelText('Name')
  expect(name).toHaveValue('Ana Putri')
  await userEvent.clear(name)
  await userEvent.type(name, 'Ana Wijaya')
  await userEvent.selectOptions(screen.getByLabelText('Role'), 'Admin')
  await userEvent.click(screen.getByRole('button', { name: 'Save changes' }))

  expect(await screen.findByRole('heading', { name: 'Ana Wijaya' })).toBeInTheDocument()
  expect(screen.getByRole('status')).toHaveTextContent('Changes saved.')
  expect(sent).toEqual({ fullName: 'Ana Wijaya', email: 'ana@example.com', role: 'ADMIN' })
})

test('deactivates a user, who can then be activated again', async () => {
  server.use(
    http.post('/api/users/2/deactivate', () => HttpResponse.json({ ...ana, status: 'DEACTIVATED' })),
    http.post('/api/users/2/activate', () => HttpResponse.json(ana)),
  )
  renderApp('/users/2')

  await userEvent.click(await screen.findByRole('button', { name: 'Deactivate' }))
  expect(await screen.findByText('Deactivated')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Activate' }))
  expect(await screen.findByText('Active')).toBeInTheDocument()
})

test('explains why the only admin cannot be deactivated', async () => {
  server.use(
    http.post('/api/users/1/deactivate', () =>
      HttpResponse.json({ error: 'Shop Admin is the only active admin' }, { status: 409 }),
    ),
  )
  renderApp('/users/1')

  await userEvent.click(await screen.findByRole('button', { name: 'Deactivate' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Shop Admin is the only active admin')
})

test('says so when the user does not exist', async () => {
  renderApp('/users/99')
  expect(await screen.findByRole('heading', { name: 'There is no user #99' })).toBeInTheDocument()
})
