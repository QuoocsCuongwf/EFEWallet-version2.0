"use client"

import { useMemo, useState } from "react"
import { ArrowDownLeft, ArrowLeft, ArrowUpRight, Filter, ReceiptText } from "lucide-react"

type TransactionItem = {
  id: string
  recipient: string
  amount: number
  note?: string
  at: string
  direction: "IN" | "OUT"
}

type TransactionsScreenProps = {
  transactions: TransactionItem[]
  onBack: () => void
  onViewTransaction: (id: string) => void
}

const currency = new Intl.NumberFormat("vi-VN", {
  style: "currency",
  currency: "VND",
  maximumFractionDigits: 0,
})

export function TransactionsScreen({
  transactions,
  onBack,
  onViewTransaction,
}: TransactionsScreenProps) {
  const [directionFilter, setDirectionFilter] = useState<"ALL" | "IN" | "OUT">("ALL")

  const filtered = useMemo(() => {
    if (directionFilter === "ALL") return transactions
    return transactions.filter((t) => t.direction === directionFilter)
  }, [transactions, directionFilter])

  const totalIn = useMemo(
    () => transactions.filter((t) => t.direction === "IN").reduce((sum, t) => sum + t.amount, 0),
    [transactions],
  )
  const totalOut = useMemo(
    () => transactions.filter((t) => t.direction === "OUT").reduce((sum, t) => sum + t.amount, 0),
    [transactions],
  )

  return (
    <div className="flex flex-col p-8 md:p-10">
      <button
        type="button"
        onClick={onBack}
        className="mb-6 inline-flex items-center gap-1.5 text-sm font-medium text-muted-foreground hover:text-foreground"
      >
        <ArrowLeft className="h-4 w-4" />
        Quay lại Dashboard
      </button>

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-2xl font-bold text-foreground">Lịch sử giao dịch</h2>
          <p className="mt-1 text-sm text-muted-foreground">
            Theo dõi toàn bộ giao dịch tiền vào và tiền ra của ví.
          </p>
        </div>
        <div className="flex items-center gap-1.5 rounded-xl border border-border bg-muted/40 p-1 text-xs font-medium">
          <Filter className="ml-2 h-3.5 w-3.5 text-muted-foreground" />
          {(
            [
              { key: "ALL", label: "Tất cả" },
              { key: "IN", label: "Tiền vào" },
              { key: "OUT", label: "Tiền ra" },
            ] as const
          ).map((item) => (
            <button
              key={item.key}
              type="button"
              onClick={() => setDirectionFilter(item.key)}
              className={`rounded-lg px-3 py-1.5 transition-colors ${
                directionFilter === item.key
                  ? "bg-background text-foreground shadow-sm"
                  : "text-muted-foreground hover:text-foreground"
              }`}
            >
              {item.label}
            </button>
          ))}
        </div>
      </div>

      {/* Summary Cards */}
      <div className="mt-6 grid grid-cols-3 gap-3">
        <div className="rounded-xl border border-border bg-card p-4">
          <p className="text-xs text-muted-foreground">Tổng giao dịch</p>
          <p className="mt-1 text-xl font-bold text-foreground tabular-nums">{transactions.length}</p>
        </div>
        <div className="rounded-xl border border-border bg-card p-4">
          <p className="text-xs text-muted-foreground">Tổng tiền vào</p>
          <p className="mt-1 text-lg font-bold text-emerald-600 tabular-nums">
            +{currency.format(totalIn)}
          </p>
        </div>
        <div className="rounded-xl border border-border bg-card p-4">
          <p className="text-xs text-muted-foreground">Tổng tiền ra</p>
          <p className="mt-1 text-lg font-bold text-destructive tabular-nums">
            -{currency.format(totalOut)}
          </p>
        </div>
      </div>

      {/* Transactions List */}
      <div className="mt-6">
        {filtered.length === 0 ? (
          <div className="flex flex-col items-center rounded-xl border border-dashed border-border p-10 text-center text-sm text-muted-foreground">
            <ReceiptText className="mb-2 h-8 w-8 opacity-40" />
            Không có giao dịch phù hợp với bộ lọc hiện tại.
          </div>
        ) : (
          <ul className="flex flex-col gap-2">
            {filtered.map((t) => (
              <li key={t.id} className="rounded-xl border border-border bg-card">
                <button
                  type="button"
                  onClick={() => onViewTransaction(t.id)}
                  className="flex w-full items-center justify-between px-4 py-3 text-left transition-colors hover:bg-muted/40"
                >
                  <div className="flex items-center gap-3">
                    <div className="flex h-9 w-9 items-center justify-center rounded-full bg-accent text-accent-foreground">
                      {t.direction === "IN" ? (
                        <ArrowDownLeft className="h-4 w-4" />
                      ) : (
                        <ArrowUpRight className="h-4 w-4" />
                      )}
                    </div>
                    <div>
                      <p className="font-mono text-xs font-medium text-foreground">{t.recipient}</p>
                      <p className="text-xs text-muted-foreground">
                        {t.note || (t.direction === "IN" ? "Nhận tiền" : "Chuyển tiền")}
                      </p>
                    </div>
                  </div>
                  <div className="text-right">
                    <p
                      className={`text-sm font-semibold tabular-nums ${
                        t.direction === "IN" ? "text-emerald-600" : "text-destructive"
                      }`}
                    >
                      {t.direction === "IN" ? "+" : "-"}
                      {currency.format(t.amount)}
                    </p>
                    <p className="text-xs text-muted-foreground">{t.at}</p>
                  </div>
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}
