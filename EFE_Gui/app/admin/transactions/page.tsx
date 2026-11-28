"use client"

import { useCallback, useEffect, useState } from "react"
import Link from "next/link"
import { getAdminTransactions, reverseAdminTransaction, type AdminTransaction } from "@/lib/admin-services"

export default function AdminTransactionsPage() {
  const [transactions, setTransactions] = useState<AdminTransaction[]>([])
  const [status, setStatus] = useState("")
  const [type, setType] = useState("")
  const [userId, setUserId] = useState("")
  const [walletAddress, setWalletAddress] = useState("")
  const [fromDate, setFromDate] = useState("")
  const [toDate, setToDate] = useState("")
  const [minAmount, setMinAmount] = useState("")
  const [maxAmount, setMaxAmount] = useState("")
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [error, setError] = useState("")

  const load = useCallback(async () => {
    setError("")
    try {
      const result = await getAdminTransactions({
        status: status || undefined,
        type: type || undefined,
        userId: userId || undefined,
        walletAddress: walletAddress || undefined,
        fromDate: fromDate || undefined,
        toDate: toDate || undefined,
        minAmount: minAmount || undefined,
        maxAmount: maxAmount || undefined,
        page,
        size: 20,
      })
      setTransactions(result.content)
      setTotalPages(result.totalPages)
    } catch {
      setError("Could not load transactions. Check your access and filters.")
    }
  }, [fromDate, maxAmount, minAmount, page, status, toDate, type, userId, walletAddress])

  useEffect(() => { void load() }, [load])

  async function reverse(transaction: AdminTransaction) {
    const reason = window.prompt("Reason for reversing this transfer:")
    if (!reason?.trim()) return
    try {
      await reverseAdminTransaction(transaction.id, reason.trim())
      await load()
    } catch {
      setError("The transfer could not be reversed. It may have already been reversed or have insufficient recipient funds.")
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold">Transactions</h1>
        <p className="mt-1 text-sm text-muted-foreground">Filter the ledger and reverse eligible successful transfers.</p>
      </div>
      {error && <p role="alert" className="rounded border border-destructive/40 p-3 text-sm">{error}</p>}
      <section className="space-y-3 rounded-lg border bg-background p-4">
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <select value={status} onChange={(event) => { setStatus(event.target.value); setPage(0) }}
            className="rounded border bg-background px-3 py-2 text-sm">
            <option value="">All statuses</option>
            {["PENDING", "SUCCESS", "FAILED", "CANCELLED", "REVERSED"].map((item) => <option key={item}>{item}</option>)}
          </select>
          <select value={type} onChange={(event) => { setType(event.target.value); setPage(0) }}
            className="rounded border bg-background px-3 py-2 text-sm">
            <option value="">All types</option>
            {["TRANSFER", "DEPOSIT", "WITHDRAW", "REFUND", "ADJUSTMENT", "PAYMENT", "RECEIVE"].map((item) => <option key={item}>{item}</option>)}
          </select>
          <input value={userId} onChange={(event) => { setUserId(event.target.value); setPage(0) }}
            placeholder="User ID" className="rounded border bg-background px-3 py-2 text-sm" />
          <input value={walletAddress} onChange={(event) => { setWalletAddress(event.target.value); setPage(0) }}
            placeholder="Wallet address" className="rounded border bg-background px-3 py-2 text-sm" />
          <input value={fromDate} onChange={(event) => { setFromDate(event.target.value); setPage(0) }}
            type="datetime-local" aria-label="From date" className="rounded border bg-background px-3 py-2 text-sm" />
          <input value={toDate} onChange={(event) => { setToDate(event.target.value); setPage(0) }}
            type="datetime-local" aria-label="To date" className="rounded border bg-background px-3 py-2 text-sm" />
          <input value={minAmount} onChange={(event) => { setMinAmount(event.target.value); setPage(0) }}
            type="number" min="0" step="0.0001" placeholder="Minimum amount" className="rounded border bg-background px-3 py-2 text-sm" />
          <input value={maxAmount} onChange={(event) => { setMaxAmount(event.target.value); setPage(0) }}
            type="number" min="0" step="0.0001" placeholder="Maximum amount" className="rounded border bg-background px-3 py-2 text-sm" />
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead><tr className="border-b text-muted-foreground">
              <th className="p-2">Created</th><th className="p-2">Type / status</th><th className="p-2">Amount</th><th className="p-2">From → To</th><th className="p-2">Description</th><th className="p-2">Action</th>
            </tr></thead>
            <tbody>{transactions.map((transaction) => (
              <tr key={transaction.id} className="border-b align-top last:border-0">
                <td className="whitespace-nowrap p-2">
                  <Link className="underline" href={`/admin/transactions/${transaction.id}`}>
                    {new Date(transaction.createdAt).toLocaleString()}
                  </Link>
                </td>
                <td className="p-2">{transaction.type}<br /><span className="text-muted-foreground">{transaction.status}</span></td>
                <td className="whitespace-nowrap p-2">{Number(transaction.amount).toLocaleString("vi-VN")} {transaction.currency}</td>
                <td className="max-w-56 break-all p-2">{transaction.fromWallet}<br />→ {transaction.toWallet}</td>
                <td className="max-w-48 p-2">{transaction.description || "—"}</td>
                <td className="p-2">
                  {transaction.type === "TRANSFER" && transaction.status === "SUCCESS" && !transaction.relatedTransactionId
                    ? <button className="underline" type="button" onClick={() => void reverse(transaction)}>Reverse</button>
                    : "—"}
                </td>
              </tr>
            ))}</tbody>
          </table>
          {transactions.length === 0 && <p className="p-3 text-sm text-muted-foreground">No transactions found.</p>}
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
