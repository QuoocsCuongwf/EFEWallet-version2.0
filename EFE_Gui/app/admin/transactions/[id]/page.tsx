"use client"

import Link from "next/link"
import { useParams } from "next/navigation"
import { useEffect, useState } from "react"
import { getAdminTransaction, type AdminTransaction } from "@/lib/admin-services"

export default function AdminTransactionDetailPage() {
  const { id } = useParams<{ id: string }>()
  const [transaction, setTransaction] = useState<AdminTransaction | null>(null)
  const [error, setError] = useState("")

  useEffect(() => {
    let active = true
    getAdminTransaction(id).then((value) => {
      if (active) setTransaction(value)
    }).catch(() => {
      if (active) setError("Could not load transaction details.")
    })
    return () => { active = false }
  }, [id])

  if (error) return <p role="alert" className="text-sm text-destructive">{error}</p>
  if (!transaction) return <p className="text-sm text-muted-foreground">Loading transaction…</p>

  const rows: Array<[string, string]> = [
    ["Transaction ID", transaction.id],
    ["Type / status", `${transaction.type} / ${transaction.status}`],
    ["Amount", `${Number(transaction.amount).toLocaleString("vi-VN")} ${transaction.currency ?? ""}`],
    ["Fee", `${Number(transaction.fee ?? 0).toLocaleString("vi-VN")} ${transaction.currency ?? ""}`],
    ["From user / wallet", `${transaction.fromUserId} / ${transaction.fromWallet}`],
    ["To user / wallet", `${transaction.toUserId} / ${transaction.toWallet}`],
    ["Idempotency key", transaction.idempotencyKey],
    ["External transaction ID", transaction.externalTransactionId || "—"],
    ["Related transaction ID", transaction.relatedTransactionId || "—"],
    ["Description", transaction.description || "—"],
    ["Created / updated", `${new Date(transaction.createdAt).toLocaleString()} / ${transaction.updatedAt ? new Date(transaction.updatedAt).toLocaleString() : "—"}`],
  ]

  return (
    <div className="space-y-6">
      <Link href="/admin/transactions" className="text-sm underline">← Transactions</Link>
      <h1 className="text-2xl font-bold">Transaction details</h1>
      <dl className="grid gap-3 rounded-lg border bg-background p-5 sm:grid-cols-2">
        {rows.map(([label, value]) => (
          <div key={label} className="min-w-0">
            <dt className="text-sm text-muted-foreground">{label}</dt>
            <dd className="break-all text-sm">{value}</dd>
          </div>
        ))}
      </dl>
    </div>
  )
}
