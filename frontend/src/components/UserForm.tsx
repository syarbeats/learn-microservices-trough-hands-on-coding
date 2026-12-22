import type { FormEvent, ReactNode } from 'react'
import type { User, UserDetails, UserRole } from '../api/types'
import { roleLabels } from '../lib/roles'
import styles from './UserForm.module.css'

interface Props {
  user?: User
  onSave: (details: UserDetails, form: HTMLFormElement) => void
  /** Feedback and the submit button. */
  children: ReactNode
}

/** The editable part of a user, for creating one and for changing one. */
export function UserForm({ user, onSave, children }: Props) {
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    const text = (name: string) => String(data.get(name)).trim()
    onSave(
      { fullName: text('fullName'), email: text('email'), role: text('role') as UserRole },
      form,
    )
  }

  return (
    <form className={styles.form} onSubmit={submit}>
      <label className="field">
        Name
        <input
          name="fullName"
          required
          maxLength={255}
          pattern=".*\S.*"
          autoComplete="off"
          defaultValue={user?.fullName}
        />
      </label>
      <label className="field">
        Email
        <input
          type="email"
          name="email"
          required
          maxLength={255}
          autoComplete="off"
          defaultValue={user?.email}
        />
      </label>
      <label className="field">
        Role
        <select name="role" defaultValue={user?.role ?? 'CUSTOMER'}>
          {Object.entries(roleLabels).map(([role, label]) => (
            <option key={role} value={role}>
              {label}
            </option>
          ))}
        </select>
      </label>
      {children}
    </form>
  )
}
