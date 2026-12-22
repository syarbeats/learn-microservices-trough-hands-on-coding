import { Link } from 'react-router'
import { useCreateUser, useUsers } from '../api/queries'
import type { User } from '../api/types'
import { Notice } from '../components/Notice'
import { UserForm } from '../components/UserForm'
import { UserStatusLabel } from '../components/UserStatusLabel'
import { formatDateTime } from '../lib/format'
import { roleLabels } from '../lib/roles'
import styles from './UsersPage.module.css'

export function UsersPage() {
  const users = useUsers()

  return (
    <>
      <div className="page-head">
        <h1>Users</h1>
        <p className="lead">
          Customers and admins of the shop. There is no sign-in yet, so roles don’t restrict anything.
        </p>
      </div>
      {users.isPending && <p role="status">Loading users…</p>}
      {users.isError && <Notice onRetry={() => void users.refetch()}>{users.error.message}</Notice>}
      {users.data && <UserTable users={users.data} />}
      <AddUser />
    </>
  )
}

function UserTable({ users }: { users: User[] }) {
  return (
    <div className="table-scroll">
      <table>
        <thead>
          <tr>
            <th scope="col">Name</th>
            <th scope="col" className="wide-only">Email</th>
            <th scope="col">Role</th>
            <th scope="col">Status</th>
            <th scope="col" className="wide-only">Added</th>
          </tr>
        </thead>
        <tbody>
          {users.map((user) => (
            <tr key={user.id}>
              <td>
                <Link to={`/users/${user.id}`}>{user.fullName}</Link>
              </td>
              <td className="wide-only">{user.email}</td>
              <td>{roleLabels[user.role]}</td>
              <td>
                <UserStatusLabel status={user.status} />
              </td>
              <td className="wide-only">{formatDateTime(user.createdAt)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

function AddUser() {
  const createUser = useCreateUser()

  return (
    <section className={styles.addUser}>
      <h2>Add a user</h2>
      <UserForm
        onSave={(details, form) => createUser.mutate(details, { onSuccess: () => form.reset() })}
      >
        {createUser.isError && <Notice>{createUser.error.message}</Notice>}
        {createUser.isSuccess && <p role="status">Added {createUser.data.fullName}.</p>}
        <button className="key primary" disabled={createUser.isPending}>
          Add user
        </button>
      </UserForm>
    </section>
  )
}
