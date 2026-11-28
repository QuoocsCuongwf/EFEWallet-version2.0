"use client"

import Link from "next/link"
import { useParams } from "next/navigation"
import { FormEvent, useEffect, useState } from "react"
import {
  getAdminRoles,
  getAdminUser,
  getAdminWalletByUser,
  setAdminUserRoles,
  type AdminRole,
  type AdminUser,
  type AdminWallet,
} from "@/lib/admin-services"

export default function AdminUserDetailPage() {
  const params = useParams<{ id: string }>()
  const [user, setUser] = useState<AdminUser | null>(null)
  const [wallet, setWallet] = useState<AdminWallet | null>(null)
  const [walletError, setWalletError] = useState("")
  const [roles, setRoles] = useState<AdminRole[]>([])
  const [selected, setSelected] = useState<string[]>([])
  const [reason, setReason] = useState("")
  const [error, setError] = useState("")
  const [saved, setSaved] = useState(false)

  useEffect(() => {
    let active = true
    Promise.all([getAdminUser(params.id), getAdminRoles()])
      .then(([nextUser, nextRoles]) => {
        if (!active) return
        setUser(nextUser)
        setRoles(nextRoles)
        setSelected(nextRoles.filter((role) => nextUser.roles.includes(role.name)).map((role) => role.id))
      })
      .catch(() => { if (active) setError("Could not load user details or role catalog.") })
    getAdminWalletByUser(params.id).then((value) => {
      if (active) setWallet(value)
    }).catch(() => {
      if (active) setWalletError("No wallet was found for this user, or wallet details are unavailable.")
    })
    return () => { active = false }
  }, [params.id])

  async function saveRoles(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError("")
    setSaved(false)
    try {
      const updated = await setAdminUserRoles(params.id, selected, reason)
      setUser(updated)
      setReason("")
      setSaved(true)
    } catch {
      setError("Could not update roles. Ensure a role is selected and the reason is valid.")
    }
  }

  if (error && !user) return <p role="alert" className="text-sm text-destructive">{error}</p>
  if (!user) return <p className="text-sm text-muted-foreground">Loading user…</p>

  return (
    <div className="space-y-6">
      <Link href="/admin/users" className="text-sm underline">← Users</Link>
      <div>
        <h1 className="text-2xl font-bold">{user.firstName} {user.lastName}</h1>
        <p className="text-sm text-muted-foreground">{user.email} · {user.enabled ? "Enabled" : "Disabled"}</p>
      </div>
      <section className="rounded-lg border bg-background p-5">
        <h2 className="text-lg font-semibold">Wallet</h2>
        {wallet ? (
          <dl className="mt-3 grid gap-2 text-sm sm:grid-cols-2">
            <dt className="text-muted-foreground">Address</dt><dd className="break-all">{wallet.walletAddress}</dd>
            <dt className="text-muted-foreground">Balance</dt><dd>{Number(wallet.balance).toLocaleString("vi-VN")} VND</dd>
            <dt className="text-muted-foreground">Status</dt><dd>{wallet.status}</dd>
            <dt className="text-muted-foreground">Wallet ID</dt><dd>{wallet.id}</dd>
          </dl>
        ) : <p className="mt-2 text-sm text-muted-foreground">{walletError || "Loading wallet…"}</p>}
      </section>
      <section className="rounded-lg border bg-background p-5">
        <h2 className="text-lg font-semibold">Roles and permissions</h2>
        <p className="mt-1 text-sm text-muted-foreground">{user.permissions.join(", ") || "No permissions"}</p>
        <form onSubmit={saveRoles} className="mt-4 space-y-3">
          <div className="grid gap-2 sm:grid-cols-2">
            {roles.map((role) => (
              <label key={role.id} className="flex items-center gap-2 rounded border p-3 text-sm">
                <input type="checkbox" checked={selected.includes(role.id)}
                  onChange={(event) => setSelected((current) => event.target.checked
                    ? [...current, role.id] : current.filter((id) => id !== role.id))} />
                <span>{role.name}</span>
                <span className="ml-auto text-xs text-muted-foreground">{role.permissions.length} permissions</span>
              </label>
            ))}
          </div>
          <div className="flex flex-col gap-3 sm:flex-row">
            <input required value={reason} onChange={(event) => setReason(event.target.value)}
              placeholder="Reason for role change" className="min-w-0 flex-1 rounded border bg-background px-3 py-2 text-sm" />
            <button className="rounded bg-primary px-4 py-2 text-sm text-primary-foreground">Save roles</button>
          </div>
        </form>
        {saved && <p className="mt-3 text-sm text-green-700">Roles updated.</p>}
        {error && <p role="alert" className="mt-3 text-sm text-destructive">{error}</p>}
      </section>
    </div>
  )
}
