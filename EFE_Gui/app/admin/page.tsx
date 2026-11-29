"use client"

import Link from "next/link"
import { useEffect, useState } from "react"
import {
  getAdminStats,
  getAdminTopWallets,
  getAdminTransactionAnalytics,
  getAdminTransactions,
  type AdminTransaction,
  type AdminTransactionAggregate,
  type AdminWallet,
} from "@/lib/admin-services"

type DashboardStats = {
  users: { total: number; active: number; locked: number; newLast7Days: number; newLast30Days: number }
  wallets: {
    total: number
    active: number
    locked: number
    totalBalance: number | string
    totalTransactions: number
    successfulTransactions: number
    failedTransactions: number
  }
}

function Metric({ label, value }: { label: string; value: string | number }) {
  return (
    <article className="rounded-lg border bg-background p-5 shadow-sm">
      <p className="text-sm text-muted-foreground">{label}</p>
      <p className="mt-2 text-2xl font-semibold">{value}</p>
    </article>
  )
}

export default function AdminDashboardPage() {
  const [stats, setStats] = useState<DashboardStats | null>(null)
  const [recent, setRecent] = useState<AdminTransaction[]>([])
  const [analytics, setAnalytics] = useState<{
    last24Hours: AdminTransactionAggregate[]
    last7Days: AdminTransactionAggregate[]
    last30Days: AdminTransactionAggregate[]
  } | null>(null)
  const [topWallets, setTopWallets] = useState<AdminWallet[]>([])
  const [error, setError] = useState("")

  useEffect(() => {
    let active = true
    Promise.all([
      getAdminStats(),
      getAdminTransactions({ page: 0, size: 8 }),
      getAdminTransactionAnalytics(),
      getAdminTopWallets(),
    ])
      .then(([nextStats, transactions, transactionAnalytics, largestWallets]) => {
        if (!active) return
        setStats(nextStats as DashboardStats)
        setRecent(transactions.content)
        setAnalytics(transactionAnalytics)
        setTopWallets(largestWallets.content)
      })
      .catch(() => {
        if (active) setError("Could not load dashboard data. Check your access and try again.")
      })
    return () => { active = false }
  }, [])

  if (error) return <p role="alert" className="rounded-md border border-destructive/40 p-4 text-sm">{error}</p>
  if (!stats || !analytics) return <p className="text-sm text-muted-foreground">Loading dashboard…</p>

  const currency = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2 })
  const periods: { label: string; aggregates: AdminTransactionAggregate[] }[] = [
    { label: "Last 24 hours", aggregates: analytics.last24Hours },
    { label: "Last 7 days", aggregates: analytics.last7Days },
    { label: "Last 30 days", aggregates: analytics.last30Days },
  ]
  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-bold">Overview</h1>
        <p className="mt-1 text-sm text-muted-foreground">Current user, wallet and transaction totals.</p>
      </div>
      <section>
        <h2 className="mb-3 text-lg font-semibold">Users</h2>
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <Metric label="All users" value={stats.users.total} />
          <Metric label="Active" value={stats.users.active} />
          <Metric label="Disabled" value={stats.users.locked} />
          <Metric label="New (7 / 30 days)" value={`${stats.users.newLast7Days} / ${stats.users.newLast30Days}`} />
        </div>
      </section>
      <section>
        <h2 className="mb-3 text-lg font-semibold">Wallets & transactions</h2>
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <Metric label="Wallets (active / locked)" value={`${stats.wallets.active} / ${stats.wallets.locked}`} />
          <Metric label="System balance (VND)" value={currency.format(Number(stats.wallets.totalBalance))} />
          <Metric label="Transactions" value={stats.wallets.totalTransactions} />
          <Metric label="Successful / failed" value={`${stats.wallets.successfulTransactions} / ${stats.wallets.failedTransactions}`} />
        </div>
      </section>
      <section className="rounded-lg border bg-background p-5">
        <div className="mb-4 flex items-center justify-between">
          <h2 className="text-lg font-semibold">Recent transactions</h2>
          <Link className="text-sm underline" href="/admin/transactions">View all</Link>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead><tr className="border-b text-muted-foreground">
              <th className="p-2">Type</th><th className="p-2">Amount</th><th className="p-2">Status</th><th className="p-2">Created</th>
            </tr></thead>
            <tbody>{recent.map((transaction) => (
              <tr className="border-b last:border-0" key={transaction.id}>
                <td className="p-2">{transaction.type}</td>
                <td className="p-2">{currency.format(Number(transaction.amount))} {transaction.currency}</td>
                <td className="p-2">{transaction.status}</td>
                <td className="p-2">{new Date(transaction.createdAt).toLocaleString()}</td>
              </tr>
            ))}</tbody>
          </table>
          {recent.length === 0 && <p className="p-3 text-sm text-muted-foreground">No transactions found.</p>}
        </div>
      </section>
      <section className="grid gap-4 lg:grid-cols-2">
        <div className="rounded-lg border bg-background p-5">
          <h2 className="mb-3 text-lg font-semibold">Transaction aggregates</h2>
          {periods.map(({ label, aggregates }) => (
            <div key={label} className="mb-4 last:mb-0">
              <h3 className="mb-2 text-sm font-medium">{label}</h3>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead><tr className="border-b text-muted-foreground">
                    <th className="p-1">Type</th><th className="p-1">Status</th><th className="p-1">Count</th><th className="p-1">Value (VND)</th>
                  </tr></thead>
                  <tbody>{aggregates.map((item) => (
                    <tr key={`${item.type}-${item.status}`} className="border-b last:border-0">
                      <td className="p-1">{item.type}</td><td className="p-1">{item.status}</td>
                      <td className="p-1">{item.count}</td><td className="p-1">{currency.format(Number(item.totalAmount))}</td>
                    </tr>
                  ))}</tbody>
                </table>
              </div>
            </div>
          ))}
        </div>
        <div className="rounded-lg border bg-background p-5">
          <h2 className="mb-3 text-lg font-semibold">Largest wallets</h2>
          <ol className="space-y-3">
            {topWallets.map((wallet) => (
              <li key={wallet.id} className="flex items-start justify-between gap-3 border-b pb-2 last:border-0">
                <span className="break-all text-sm">{wallet.walletAddress}</span>
                <span className="whitespace-nowrap text-sm font-medium">{currency.format(Number(wallet.balance))} VND</span>
              </li>
            ))}
          </ol>
          {topWallets.length === 0 && <p className="text-sm text-muted-foreground">No wallets found.</p>}
        </div>
      </section>
    </div>
  )
}
