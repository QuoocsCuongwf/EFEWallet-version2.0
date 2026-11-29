"use client"

import { FormEvent, useCallback, useEffect, useState } from "react"
import Link from "next/link"
import {
  adjustWallet,
  depositToWallet,
  getAdminWallets,
  setAdminWalletStatus,
  withdrawFromWallet,
  type AdminWallet,
} from "@/lib/admin-services"

export default function AdminWalletsPage() {
  const [wallets, setWallets] = useState<AdminWallet[]>([])
  const [query, setQuery] = useState("")
  const [status, setStatus] = useState("")
  const [minBalance, setMinBalance] = useState("")
  const [maxBalance, setMaxBalance] = useState("")
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [error, setError] = useState("")
  const [notice, setNotice] = useState("")
  const [busy, setBusy] = useState(false)

  const load = useCallback(async () => {
    setError("")
    try {
      const result = await getAdminWallets({
        walletAddress: /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(query)
          ? undefined : query || undefined,
        userId: /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(query)
          ? query : undefined,
        status: status || undefined,
        minBalance: minBalance || undefined,
        maxBalance: maxBalance || undefined,
        page,
        size: 20,
      })
      setWallets(result.content)
      setTotalPages(result.totalPages)
    } catch {
      setError("Could not load wallets. Check your access and try again.")
    }
  }, [maxBalance, minBalance, page, query, status])

  useEffect(() => { void load() }, [load])

  async function toggle(wallet: AdminWallet) {
    const reason = window.prompt(`Reason for ${wallet.status === "LOCKED" ? "unlocking" : "locking"} wallet:`)
    if (!reason?.trim()) return
    try {
      await setAdminWalletStatus(wallet.id, wallet.status === "LOCKED" ? "ACTIVATE" : "LOCKED", reason.trim())
      await load()
    } catch {
      setError("Could not update wallet status.")
    }
  }

  async function submitOperation(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const formElement = event.currentTarget
    const form = new FormData(formElement)
    const walletId = String(form.get("walletId"))
    const operation = String(form.get("operation"))
    const amount = Number(form.get("amount"))
    const description = String(form.get("description")).trim()
    if (!walletId || !Number.isFinite(amount) || amount <= 0 || !description) {
      setError("Select a wallet and provide a valid positive amount and reason.")
      return
    }
    setBusy(true)
    setError("")
    setNotice("")
    try {
      if (operation === "deposit" || operation === "withdraw") {
        const input = {
          amount,
          description,
          externalTransactionId: String(form.get("externalTransactionId") || "").trim() || undefined,
        }
        if (operation === "deposit") await depositToWallet(walletId, input)
        else await withdrawFromWallet(walletId, input)
      } else {
        await adjustWallet(walletId, {
          amount,
          direction: String(form.get("direction")) as "CREDIT" | "DEBIT",
          description,
        })
      }
      setNotice("Financial operation completed.")
      formElement.reset()
      await load()
    } catch {
      setError("Financial operation failed. Check wallet status and available balance.")
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold">Wallets</h1>
        <p className="mt-1 text-sm text-muted-foreground">Search, lock or operate on a wallet. Financial changes are recorded and idempotent.</p>
      </div>
      {error && <p role="alert" className="rounded border border-destructive/40 p-3 text-sm">{error}</p>}
      {notice && <p role="status" className="rounded border border-green-600/30 p-3 text-sm">{notice}</p>}
      <form onSubmit={submitOperation} className="grid gap-3 rounded-lg border bg-background p-4 sm:grid-cols-2 lg:grid-cols-6">
        <select required name="walletId" className="rounded border bg-background px-3 py-2 text-sm">
          <option value="">Select wallet</option>
          {wallets.map((wallet) => <option key={wallet.id} value={wallet.id}>{wallet.walletAddress} · {wallet.status}</option>)}
        </select>
        <select name="operation" className="rounded border bg-background px-3 py-2 text-sm">
          <option value="deposit">Deposit</option><option value="withdraw">Withdraw</option><option value="adjust">Adjustment</option>
        </select>
        <input required name="amount" type="number" min="0.0001" step="0.0001" placeholder="Amount"
          className="rounded border bg-background px-3 py-2 text-sm" />
        <select name="direction" className="rounded border bg-background px-3 py-2 text-sm">
          <option value="CREDIT">Adjustment credit</option><option value="DEBIT">Adjustment debit</option>
        </select>
        <input required name="description" placeholder="Reason / voucher" className="rounded border bg-background px-3 py-2 text-sm" />
        <input name="externalTransactionId" placeholder="External transaction ID (optional)" className="rounded border bg-background px-3 py-2 text-sm" />
        <button disabled={busy} className="rounded bg-primary px-4 py-2 text-sm text-primary-foreground disabled:opacity-50">
          {busy ? "Processing…" : "Submit operation"}
        </button>
      </form>
      <section className="space-y-3 rounded-lg border bg-background p-4">
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <input value={query} onChange={(event) => { setQuery(event.target.value); setPage(0) }}
            placeholder="Wallet address or user ID" className="rounded border bg-background px-3 py-2 text-sm" />
          <select value={status} onChange={(event) => { setStatus(event.target.value); setPage(0) }}
            className="rounded border bg-background px-3 py-2 text-sm">
            <option value="">All statuses</option><option value="ACTIVATE">Active</option><option value="LOCKED">Locked</option>
          </select>
          <input value={minBalance} onChange={(event) => { setMinBalance(event.target.value); setPage(0) }}
            type="number" min="0" step="0.0001" placeholder="Minimum balance"
            className="rounded border bg-background px-3 py-2 text-sm" />
          <input value={maxBalance} onChange={(event) => { setMaxBalance(event.target.value); setPage(0) }}
            type="number" min="0" step="0.0001" placeholder="Maximum balance"
            className="rounded border bg-background px-3 py-2 text-sm" />
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead><tr className="border-b text-muted-foreground">
              <th className="p-2">Address</th><th className="p-2">User ID</th><th className="p-2">Balance</th><th className="p-2">Status / lock reason</th><th className="p-2">Action</th>
            </tr></thead>
            <tbody>{wallets.map((wallet) => (
              <tr key={wallet.id} className="border-b last:border-0">
                <td className="max-w-56 break-all p-2">
                  <Link className="underline" href={`/admin/wallets/${wallet.id}`}>{wallet.walletAddress}</Link>
                </td>
                <td className="max-w-48 break-all p-2">{wallet.userId}</td>
                <td className="p-2">{Number(wallet.balance).toLocaleString("vi-VN")} VND</td>
                <td className="p-2">{wallet.status}{wallet.lockedReason ? ` · ${wallet.lockedReason}` : ""}</td>
                <td className="p-2"><button type="button" className="underline" onClick={() => void toggle(wallet)}>
                  {wallet.status === "LOCKED" ? "Unlock" : "Lock"}
                </button></td>
              </tr>
            ))}</tbody>
          </table>
          {wallets.length === 0 && <p className="p-3 text-sm text-muted-foreground">No wallets found.</p>}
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
