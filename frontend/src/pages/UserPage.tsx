import { Link, useParams } from 'react-router'
import { ApiError } from '../api/client'
import { useSetUserActive, useUpdateUser, useUser } from '../api/queries'
import type { User } from '../api/types'
import { Notice } from '../components/Notice'
import { UserForm } from '../components/UserForm'
import { UserStatusLabel } from '../components/UserStatusLabel'
import { formatDateTime } from '../lib/format'
import { NotFoundPage } from './NotFoundPage'
import styles from './UserPage.module.css'

export function UserPage() {
  const id = Number(useParams().userId)
  return Number.isInteger(id) && id > 0 ? <UserAccount key={id} id={id} /> : <NotFoundPage />
}

function UserAccount({ id }: { id: number }) {
  const { data: user, error, isError, refetch } = useUser(id)

  if (error instanceof ApiError && error.status === 404) {
    return (
      <div className="empty">
        <h1>There is no user #{id}</h1>
        <Link to="/users" className="key">
          See all users
        </Link>
      </div>
    )
  }

  return (
    <>
      <div className="page-head">
        <h1>{user?.fullName ?? `User #${id}`}</h1>
        {user && (
          <p className="soft">
            <UserStatusLabel status={user.status} />, added {formatDateTime(user.createdAt)}
          </p>
        )}
      </div>
      {isError && <Notice onRetry={() => void refetch()}>{error.message}</Notice>}
      {!user && !isError && <p role="status">Loading user…</p>}
      {user && (
        <>
          <Details user={user} />
          <Access user={user} />
        </>
      )}
    </>
  )
}

function Details({ user }: { user: User }) {
  const updateUser = useUpdateUser()

  return (
    <UserForm
      user={user}
      onSave={(details) => updateUser.mutate({ id: user.id, ...details })}
    >
      {updateUser.isError && <Notice>{updateUser.error.message}</Notice>}
      {updateUser.isSuccess && <p role="status">Changes saved.</p>}
      <button className="key primary" disabled={updateUser.isPending}>
        Save changes
      </button>
    </UserForm>
  )
}

function Access({ user }: { user: User }) {
  const setActive = useSetUserActive()
  const active = user.status === 'ACTIVE'

  return (
    <section className={styles.access}>
      <h2>{active ? 'Deactivate this user' : 'Activate this user'}</h2>
      <p>
        {active
          ? 'The account stays in the list and can be activated again.'
          : 'The account is no longer in use. Its details were kept.'}
      </p>
      {setActive.isError && <Notice>{setActive.error.message}</Notice>}
      <button
        type="button"
        className="key"
        disabled={setActive.isPending}
        onClick={() => setActive.mutate({ id: user.id, active: !active })}
      >
        {active ? 'Deactivate' : 'Activate'}
      </button>
    </section>
  )
}
