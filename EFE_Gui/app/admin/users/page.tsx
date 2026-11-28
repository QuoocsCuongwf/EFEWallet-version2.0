"use client"

import Link from "next/link"
import { FormEvent, useCallback, useEffect, useState } from "react"
import { createAdminUser, getAdminRoles, getAdminUsers, setAdminUserStatus, type AdminRole, type AdminUser } from "@/lib/admin-services"

export default function AdminUsersPage() {
  const [users, setUsers] = useState<AdminUser[]>([])
  const [roles, setRoles] = useState<AdminRole[]>([])
  const [keyword, setKeyword] = useState("")
  const [role, setRole] = useState("")
  const [enabled, setEnabled] = useState("")
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [error, setError] = useState("")
  const [busy, setBusy] = useState(false)

  const load = useCallback(async () => {
    setError("")
    try {
      const result = await getAdminUsers({
        keyword: keyword || undefined,
        role: role || undefined,
        enabled: enabled === "" ? undefined : enabled === "true",
        page,
        size: 20,
      })
      setUsers(result.content)
      setTotalPages(result.totalPages)
    } catch {
      setError("Could not load users. Check your access and try again.")
    }
  }, [enabled, keyword, page, role])

  useEffect(() => { void load() }, [load])
  useEffect(() => {
    getAdminRoles().then(setRoles).catch(() => setError("Could not load roles."))
  }, [])

  async function toggleStatus(user: AdminUser) {
    const reason = window.prompt(`Reason for ${user.enabled ? "disabling" : "enabling"} ${user.email}:`)
    if (!reason?.trim()) return
    try {
      await setAdminUserStatus(user.id, !user.enabled, reason.trim())
      await load()
    } catch {
      setError("The user status could not be changed.")
    }
  }

  async function createUser(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const formElement = event.currentTarget
    const form = new FormData(formElement)
    setBusy(true)
    setError("")
    try {
      await createAdminUser({
        firstName: String(form.get("firstName")),
        lastName: String(form.get("lastName")),
        email: String(form.get("email")),
        password: String(form.get("password")),
        roleIds: [String(form.get("roleId") || "")].filter(Boolean),
      })
      formElement.reset()
      setPage(0)
      await load()
    } catch {
      setError("Could not create the user. Verify the form and try again.")
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold">Users</h1>
        <p className="mt-1 text-sm text-muted-foreground">Search, create, enable or disable user accounts.</p>
      </div>
      {error && <p role="alert" className="rounded border border-destructive/40 p-3 text-sm">{error}</p>}
      <form onSubmit={createUser} className="grid gap-3 rounded-lg border bg-background p-4 sm:grid-cols-2 lg:grid-cols-6">
        <input required name="firstName" placeholder="First name" className="rounded border bg-background px-3 py-2 text-sm" />
        <input required name="lastName" placeholder="Last name" className="rounded border bg-background px-3 py-2 text-sm" />
        <input required type="email" name="email" placeholder="Email" className="rounded border bg-background px-3 py-2 text-sm" />
        <input required minLength={8} type="password" name="password" placeholder="Temporary password" className="rounded border bg-background px-3 py-2 text-sm" />
        <select name="roleId" className="rounded border bg-background px-3 py-2 text-sm">
          <option value="">Default USER role</option>
          {roles.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
        </select>
        <button disabled={busy} className="rounded bg-primary px-4 py-2 text-sm text-primary-foreground disabled:opacity-50">
          {busy ? "Creating…" : "Create user"}
        </button>
      </form>
      <section className="space-y-3 rounded-lg border bg-background p-4">
        <div className="grid gap-3 sm:grid-cols-3">
          <input value={keyword} onChange={(event) => { setKeyword(event.target.value); setPage(0) }}
            placeholder="Search name or email" className="rounded border bg-background px-3 py-2 text-sm" />
          <select value={role} onChange={(event) => { setRole(event.target.value); setPage(0) }}
            className="rounded border bg-background px-3 py-2 text-sm">
            <option value="">All roles</option>
            {roles.map((item) => <option key={item.id} value={item.name}>{item.name}</option>)}
          </select>
          <select value={enabled} onChange={(event) => { setEnabled(event.target.value); setPage(0) }}
            className="rounded border bg-background px-3 py-2 text-sm">
            <option value="">All statuses</option><option value="true">Enabled</option><option value="false">Disabled</option>
          </select>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead><tr className="border-b text-muted-foreground">
              <th className="p-2">Name</th><th className="p-2">Email</th><th className="p-2">Roles</th><th className="p-2">Status</th><th className="p-2">Actions</th>
            </tr></thead>
            <tbody>{users.map((user) => (
              <tr key={user.id} className="border-b last:border-0">
                <td className="p-2"><Link className="underline" href={`/admin/users/${user.id}`}>{user.firstName} {user.lastName}</Link></td>
                <td className="p-2">{user.email}</td><td className="p-2">{user.roles.join(", ")}</td>
                <td className="p-2">{user.enabled ? "Enabled" : "Disabled"}</td>
                <td className="p-2"><button className="underline" type="button" onClick={() => void toggleStatus(user)}>
                  {user.enabled ? "Disable" : "Enable"}
                </button></td>
              </tr>
            ))}</tbody>
          </table>
          {users.length === 0 && <p className="p-3 text-sm text-muted-foreground">No users found.</p>}
        </div>
        <div className="flex items-center justify-between text-sm">
          <button disabled={page === 0} onClick={() => setPage((value) => value - 1)} className="rounded border px-3 py-1 disabled:opacity-50">Previous</button>
          <span>Page {page + 1} of {Math.max(totalPages, 1)}</span>
          <button disabled={page + 1 >= totalPages} onClick={() => setPage((value) => value + 1)} className="rounded border px-3 py-1 disabled:opacity-50">Next</button>
        </div>
      </section>
    </div>
  )
}
