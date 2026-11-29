"use client"

import Link from "next/link"
import { useParams } from "next/navigation"
import { useEffect, useState } from "react"
import { getAdminWalletDetail, type AdminWalletDetail } from "@/lib/admin-services"

export default function AdminWalletDetailPage() {
  const { walletId } = useParams<{ walletId: string }>()
  const [detail, setDetail] = useState<AdminWalletDetail | null>(null)
  const [error, setError] = useState("")

  useEffect(() => {
    let active = true
    getAdminWalletDetail(walletId).then((value) => {
      if (active) setDetail(value)
    }).catch(() => {
      if (active) setError("Could not load wallet details.")
    })
    return () => { active = false }
  }, [walletId])

  if (error) return <p role="alert" className="text-sm text-destructive">{error}</p>
  if (!detail) return <p className="text-sm text-muted-foreground">Loading wallet…</p>

  const { wallet, recentTransactions } = detail
  return (
    <div className="space-y-6">
      <Link href="/admin/wallets" className="text-sm underline">← Wallets</Link>
      <div>
        <h1 className="text-2xl font-bold">Wallet details</h1>
        <p className="break-all text-sm text-muted-foreground">{wallet.walletAddress}</p>
      </div>
      <section className="grid gap-3 rounded-lg border bg-background p-5 sm:grid-cols-2">
        <div><p className="text-sm text-muted-foreground">User ID</p><p className="break-all">{wallet.userId}</p></div>
        <div><p className="text-sm text-muted-foreground">Wallet ID</p><p className="break-all">{wallet.id}</p></div>
        <div><p className="text-sm text-muted-foreground">Balance</p><p>{Number(wallet.balance).toLocaleString("vi-VN")} VND</p></div>
        <div><p className="text-sm text-muted-foreground">Status</p><p>{wallet.status}</p></div>
        {wallet.status === "LOCKED" && <>
          <div><p className="text-sm text-muted-foreground">Lock reason</p><p>{wallet.lockedReason || "—"}</p></div>
          <div><p className="text-sm text-muted-foreground">Locked at / by</p><p>{wallet.lockedAt ? new Date(wallet.lockedAt).toLocaleString() : "—"} · {wallet.lockedBy || "—"}</p></div>
        </>}
      </section>
      <section className="rounded-lg border bg-background p-5">
        <h2 className="mb-3 text-lg font-semibold">Recent transactions</h2>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead><tr className="border-b text-muted-foreground">
              <th className="p-2">Created</th><th className="p-2">Type</th><th className="p-2">Amount</th><th className="p-2">Status</th>
            </tr></thead>
            <tbody>{recentTransactions.map((transaction) => (
              <tr key={transaction.id} className="border-b last:border-0">
                <td className="p-2"><Link className="underline" href={`/admin/transactions/${transaction.id}`}>{new Date(transaction.createdAt).toLocaleString()}</Link></td>
                <td className="p-2">{transaction.type}</td>
                <td className="p-2">{Number(transaction.amount).toLocaleString("vi-VN")} {transaction.currency}</td>
                <td className="p-2">{transaction.status}</td>
              </tr>
            ))}</tbody>
          </table>
          {recentTransactions.length === 0 && <p className="text-sm text-muted-foreground">No transactions found.</p>}
        </div>
      </section>
    </div>
  )
}
