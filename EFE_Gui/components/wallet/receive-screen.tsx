"use client"

import { useState } from "react"
import { ArrowLeft, Check, Copy, QrCode, Wallet } from "lucide-react"
import { toast } from "sonner"
import { Button } from "@/components/ui/button"

type ReceiveScreenProps = {
  user: { fullName: string; email: string; walletAddress?: string | null }
  balance: number
  onBack: () => void
  onTransfer: () => void
}

const currency = new Intl.NumberFormat("vi-VN", {
  style: "currency",
  currency: "VND",
  maximumFractionDigits: 0,
})

export function ReceiveScreen({ user, balance, onBack, onTransfer }: ReceiveScreenProps) {
  const [copied, setCopied] = useState<string | null>(null)

  function copyValue(label: string, value: string) {
    navigator.clipboard?.writeText(value).catch(() => {})
    setCopied(label)
    toast.success(`Đã sao chép ${label}`)
    setTimeout(() => setCopied(null), 1800)
  }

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

      <div className="mx-auto w-full max-w-md">
        <h2 className="text-2xl font-bold text-foreground">Nhận tiền</h2>
        <p className="mt-1 text-sm text-muted-foreground">
          Chia sẻ địa chỉ ví hoặc email để nhận chuyển khoản tức thì trên EFEWallet.
        </p>

        {/* Visual QR / Wallet Card */}
        <div className="mt-6 flex flex-col items-center rounded-2xl border border-border bg-card p-6 text-center shadow-sm">
          <div className="brand-gradient flex h-28 w-28 items-center justify-center rounded-2xl text-primary-foreground shadow-md">
            <QrCode className="h-16 w-16" aria-hidden="true" />
          </div>
          <p className="mt-4 text-base font-semibold text-foreground">{user.fullName}</p>
          <p className="mt-1 text-xs text-muted-foreground">
            Số dư hiện tại:{" "}
            <span className="font-semibold text-foreground tabular-nums">
              {currency.format(balance)}
            </span>
          </p>

          <div className="mt-6 w-full space-y-3 text-left">
            <div className="rounded-xl border border-border bg-muted/40 p-3.5">
              <div className="flex items-center justify-between">
                <span className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
                  <Wallet className="h-3.5 w-3.5" />
                  Địa chỉ ví
                </span>
                {user.walletAddress && (
                  <button
                    type="button"
                    onClick={() => copyValue("địa chỉ ví", user.walletAddress!)}
                    className="inline-flex items-center gap-1 text-xs font-semibold text-primary hover:underline"
                  >
                    {copied === "địa chỉ ví" ? (
                      <>
                        <Check className="h-3.5 w-3.5" /> Đã chép
                      </>
                    ) : (
                      <>
                        <Copy className="h-3.5 w-3.5" /> Sao chép
                      </>
                    )}
                  </button>
                )}
              </div>
              <p className="mt-1.5 break-all font-mono text-xs text-foreground">
                {user.walletAddress ?? "Đang khởi tạo ví..."}
              </p>
            </div>

            <div className="rounded-xl border border-border bg-muted/40 p-3.5">
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-muted-foreground">Email nhận tiền</span>
                <button
                  type="button"
                  onClick={() => copyValue("email", user.email)}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-primary hover:underline"
                >
                  {copied === "email" ? (
                    <>
                      <Check className="h-3.5 w-3.5" /> Đã chép
                    </>
                  ) : (
                    <>
                      <Copy className="h-3.5 w-3.5" /> Sao chép
                    </>
                  )}
                </button>
              </div>
              <p className="mt-1.5 text-sm font-medium text-foreground">{user.email}</p>
            </div>
          </div>

          <div className="mt-6 flex w-full gap-3">
            <Button
              className="flex-1"
              onClick={() =>
                copyValue("địa chỉ ví", user.walletAddress ?? user.email)
              }
            >
              <Copy className="h-4 w-4" />
              Sao chép địa chỉ
            </Button>
            <Button variant="outline" className="flex-1" onClick={onTransfer}>
              Chuyển tiền
            </Button>
          </div>
        </div>
      </div>
    </div>
  )
}
