"use client"

import Link from "next/link"
import { usePathname, useRouter } from "next/navigation"
import { useEffect, useState } from "react"
import { clearToken, getToken, getUser, setUser } from "@/lib/auth-storage"
import { getProfile } from "@/lib/services"

const navigation = [
  { href: "/admin", label: "Overview" },
  { href: "/admin/users", label: "Users" },
  { href: "/admin/wallets", label: "Wallets" },
  { href: "/admin/transactions", label: "Transactions" },
  { href: "/admin/roles", label: "Roles & permissions" },
  { href: "/admin/audit-logs", label: "Audit logs" },
]

export default function AdminLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  const [authorized, setAuthorized] = useState(false)
  const [checking, setChecking] = useState(true)
  const [error, setError] = useState("")
  const router = useRouter()
  const pathname = usePathname()

  useEffect(() => {
    let active = true
    async function verifyAdmin() {
      if (!getToken()) {
        router.replace("/")
        return
      }
      try {
        const profile = await getProfile()
        if (!active) return
        if (!profile.enabled || !profile.roles?.includes("ADMIN")) {
          setError("Administrator access is required.")
          return
        }
        const saved = getUser()
        setUser({
          fullName: [profile.firstName, profile.lastName].filter(Boolean).join(" ") || saved?.fullName || profile.email || "",
          email: profile.email ?? saved?.email ?? "",
          id: profile.id,
          roles: profile.roles,
          permissions: profile.permissions,
          enabled: profile.enabled,
          walletAddress: saved?.walletAddress,
        })
        setAuthorized(true)
      } catch {
        if (active) setError("Unable to verify your administrator session.")
      } finally {
        if (active) setChecking(false)
      }
    }
    void verifyAdmin()
    return () => {
      active = false
    }
  }, [router])

  function signOut() {
    clearToken()
    router.replace("/")
  }

  if (checking) {
    return <main className="p-8 text-sm text-muted-foreground">Verifying administrator access…</main>
  }

  if (!authorized) {
    return (
      <main className="mx-auto max-w-xl p-8">
        <h1 className="text-xl font-semibold">Access denied</h1>
        <p className="mt-2 text-sm text-muted-foreground">{error || "Administrator access is required."}</p>
        <Link className="mt-5 inline-block underline" href="/">Return to wallet</Link>
      </main>
    )
  }

  return (
    <div className="min-h-screen bg-muted/30 md:flex">
      <aside className="border-b bg-background p-5 md:min-h-screen md:w-64 md:border-b-0 md:border-r">
        <Link href="/admin" className="text-lg font-bold">EFEWallet Admin</Link>
        <nav className="mt-6 flex gap-2 overflow-x-auto md:flex-col">
          {navigation.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              className={`whitespace-nowrap rounded-md px-3 py-2 text-sm ${
                pathname === item.href ? "bg-primary text-primary-foreground" : "hover:bg-muted"
              }`}
            >
              {item.label}
            </Link>
          ))}
        </nav>
      </aside>
      <section className="min-w-0 flex-1">
        <header className="flex items-center justify-between border-b bg-background px-6 py-4">
          <div className="font-medium">Administration</div>
          <div className="flex items-center gap-4 text-sm">
            <Link className="underline" href="/">Wallet</Link>
            <button type="button" className="text-muted-foreground hover:text-foreground" onClick={signOut}>
              Sign out
            </button>
          </div>
        </header>
        <main className="mx-auto max-w-7xl p-4 md:p-8">{children}</main>
      </section>
    </div>
  )
}
