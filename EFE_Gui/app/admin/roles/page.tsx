"use client"

import { FormEvent, useEffect, useState } from "react"
import {
  deleteAdminRole,
  getAdminPermissions,
  getAdminRoles,
  saveAdminRole,
  type AdminPermission,
  type AdminRole,
} from "@/lib/admin-services"

export default function AdminRolesPage() {
  const [roles, setRoles] = useState<AdminRole[]>([])
  const [permissions, setPermissions] = useState<AdminPermission[]>([])
  const [selectedId, setSelectedId] = useState("")
  const [name, setName] = useState("")
  const [permissionIds, setPermissionIds] = useState<string[]>([])
  const [reason, setReason] = useState("")
  const [error, setError] = useState("")
  const [notice, setNotice] = useState("")

  async function load() {
    try {
      const [nextRoles, nextPermissions] = await Promise.all([getAdminRoles(), getAdminPermissions()])
      setRoles(nextRoles)
      setPermissions(nextPermissions)
    } catch {
      setError("Could not load roles and permissions.")
    }
  }

  useEffect(() => { void load() }, [])

  function chooseRole(id: string) {
    setSelectedId(id)
    const role = roles.find((item) => item.id === id)
    setName(role?.name ?? "")
    setPermissionIds(role?.permissions.map((permission) => permission.id) ?? [])
    setReason("")
    setError("")
    setNotice("")
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError("")
    setNotice("")
    try {
      await saveAdminRole({ name: name.trim(), permissionIds, reason: reason.trim() || undefined }, selectedId || undefined)
      setNotice(selectedId ? "Role updated." : "Role created.")
      setSelectedId("")
      setName("")
      setPermissionIds([])
      setReason("")
      await load()
    } catch {
      setError("Could not save this role. Check its name and permissions.")
    }
  }

  async function removeRole(id: string) {
    if (!window.confirm("Delete this custom role?")) return
    try {
      await deleteAdminRole(id)
      if (selectedId === id) chooseRole("")
      await load()
    } catch {
      setError("Could not delete the role. System roles cannot be deleted.")
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold">Roles & permissions</h1>
        <p className="mt-1 text-sm text-muted-foreground">Manage custom role permission sets. Default USER and ADMIN roles cannot be renamed or deleted.</p>
      </div>
      {error && <p role="alert" className="rounded border border-destructive/40 p-3 text-sm">{error}</p>}
      {notice && <p role="status" className="rounded border border-green-600/30 p-3 text-sm">{notice}</p>}
      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_2fr]">
        <section className="rounded-lg border bg-background p-4">
          <div className="mb-3 flex items-center justify-between">
            <h2 className="font-semibold">Roles</h2>
            <button type="button" className="text-sm underline" onClick={() => chooseRole("")}>New role</button>
          </div>
          <ul className="space-y-2">
            {roles.map((role) => (
              <li key={role.id} className="flex items-center gap-2">
                <button type="button" onClick={() => chooseRole(role.id)}
                  className={`flex-1 rounded border p-3 text-left text-sm ${selectedId === role.id ? "border-primary" : ""}`}>
                  <span className="font-medium">{role.name}</span>
                  <span className="ml-2 text-muted-foreground">{role.permissions.length} permissions</span>
                </button>
                {!["USER", "ADMIN"].includes(role.name) &&
                  <button type="button" className="px-2 text-sm text-destructive" onClick={() => void removeRole(role.id)}>Delete</button>}
              </li>
            ))}
          </ul>
        </section>
        <form onSubmit={save} className="space-y-4 rounded-lg border bg-background p-4">
          <h2 className="font-semibold">{selectedId ? `Edit ${name}` : "Create role"}</h2>
          <label className="block text-sm">
            Role name
            <input required value={name} onChange={(event) => setName(event.target.value)}
              className="mt-1 block w-full rounded border bg-background px-3 py-2" />
          </label>
          <div>
            <p className="mb-2 text-sm font-medium">Permissions</p>
            <div className="grid gap-2 sm:grid-cols-2">
              {permissions.map((permission) => (
                <label key={permission.id} className="flex items-center gap-2 rounded border p-2 text-sm">
                  <input type="checkbox" checked={permissionIds.includes(permission.id)}
                    onChange={(event) => setPermissionIds((current) => event.target.checked
                      ? [...current, permission.id] : current.filter((id) => id !== permission.id))} />
                  {permission.name}
                </label>
              ))}
            </div>
          </div>
          <input value={reason} onChange={(event) => setReason(event.target.value)}
            placeholder="Reason (optional)" className="w-full rounded border bg-background px-3 py-2 text-sm" />
          <button className="rounded bg-primary px-4 py-2 text-sm text-primary-foreground">Save role</button>
        </form>
      </div>
    </div>
  )
}
