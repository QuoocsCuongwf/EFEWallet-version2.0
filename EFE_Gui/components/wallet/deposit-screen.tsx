"use client"

import { useState, type FormEvent } from "react"
import { ArrowLeft, CreditCard, ExternalLink, Loader2, ShieldCheck, Smartphone, Wallet } from "lucide-react"
import { toast } from "sonner"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { getErrorMessage } from "@/lib/api"
import { initiateDeposit, type PaymentProvider } from "@/lib/services"

type DepositScreenProps = {
  balance: number
  onBack: () => void
}

const currency = new Intl.NumberFormat("vi-VN", {
  style: "currency",
  currency: "VND",
  maximumFractionDigits: 0,
})

const PROVIDERS: Array<{
  id: PaymentProvider
  name: string
  subtitle: string
  badge: string
  icon: typeof Smartphone
}> = [
  {
    id: "MOMO",
    name: "MoMo Sandbox",
    subtitle: "Ví điện tử & QR MoMo v2",
    badge: "Nhanh",
    icon: Smartphone,
  },
  {
    id: "VNPAY",
    name: "VNPay Sandbox",
    subtitle: "Thẻ ATM nội địa / QR ngân hàng",
    badge: "Phổ biến",
    icon: Wallet,
  },
  {
    id: "STRIPE",
    name: "Stripe Sandbox",
    subtitle: "Thẻ Visa / Mastercard quốc tế",
    badge: "Quốc tế",
    icon: CreditCard,
  },
]

export function DepositScreen({ balance, onBack }: DepositScreenProps) {
  const [provider, setProvider] = useState<PaymentProvider>("VNPAY")
  const [amountText, setAmountText] = useState("100000")
  const [description, setDescription] = useState("")
  const [loading, setLoading] = useState(false)

  const amount = Number(amountText.replace(/\D/g, ""))

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    if (loading) return
    if (!amount || amount < 10_000) {
      toast.error("Số tiền nạp tối thiểu là 10.000 đ.")
      return
    }
    if (amount > 50_000_000) {
      toast.error("Số tiền nạp tối đa là 50.000.000 đ.")
      return
    }
    setLoading(true)
    try {
      const res = await initiateDeposit({
        amount,
        provider,
        description: description.trim() || undefined,
      })
      toast.success(`Đang chuyển tới cổng thanh toán ${provider}...`)
      window.location.href = res.payUrl
    } catch (error) {
      toast.error(getErrorMessage(error))
      setLoading(false)
    }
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

      <div className="mx-auto w-full max-w-lg">
        <h2 className="text-2xl font-bold text-foreground">Nạp tiền vào ví</h2>
        <p className="mt-1 text-sm text-muted-foreground">
          Số dư hiện tại:{" "}
          <span className="font-semibold text-foreground tabular-nums">
            {currency.format(balance)}
          </span>
        </p>

        <form onSubmit={handleSubmit} className="mt-7 flex flex-col gap-5">
          {/* Payment gateway selection */}
          <div className="flex flex-col gap-2">
            <Label>Chọn cổng thanh toán</Label>
            <div className="grid gap-2.5 sm:grid-cols-3">
              {PROVIDERS.map((p) => {
                const Icon = p.icon
                const active = provider === p.id
                return (
                  <button
                    key={p.id}
                    type="button"
                    onClick={() => setProvider(p.id)}
                    className={`flex flex-col items-start rounded-xl border p-3.5 text-left transition-all ${
                      active
                        ? "border-primary bg-primary/5 ring-2 ring-primary/20"
                        : "border-border bg-card hover:border-primary/40"
                    }`}
                  >
                    <div className="flex w-full items-center justify-between">
                      <Icon className={`h-5 w-5 ${active ? "text-primary" : "text-muted-foreground"}`} />
                      <span className="rounded-full bg-muted px-2 py-0.5 text-[10px] font-semibold text-muted-foreground">
                        {p.badge}
                      </span>
                    </div>
                    <p className="mt-2.5 text-sm font-semibold text-foreground">{p.name}</p>
                    <p className="mt-0.5 text-xs text-muted-foreground">{p.subtitle}</p>
                  </button>
                )
              })}
            </div>
          </div>

          {/* Amount */}
          <div className="flex flex-col gap-2">
            <Label htmlFor="deposit-amount">Số tiền nạp (VND)</Label>
            <Input
              id="deposit-amount"
              inputMode="numeric"
              required
              placeholder="100.000"
              value={amount ? amount.toLocaleString("vi-VN") : ""}
              onChange={(e) => setAmountText(e.target.value)}
              className="text-lg font-semibold tabular-nums"
            />
            <div className="flex flex-wrap gap-2">
              {[50_000, 100_000, 200_000, 500_000, 1_000_000].map((preset) => (
                <button
                  key={preset}
                  type="button"
                  onClick={() => setAmountText(String(preset))}
                  className="rounded-full border border-border bg-muted px-3 py-1 text-xs font-medium text-muted-foreground transition-colors hover:border-primary hover:text-primary"
                >
                  {currency.format(preset)}
                </button>
              ))}
            </div>
          </div>

          {/* Description */}
          <div className="flex flex-col gap-2">
            <Label htmlFor="deposit-note">Nội dung nạp tiền</Label>
            <Input
              id="deposit-note"
              placeholder="Nạp tiền vào ví EFEWallet (tuỳ chọn)"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
          </div>

          <Button type="submit" disabled={loading} className="mt-2 h-12 w-full text-base">
            {loading ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                Đang khởi tạo giao dịch...
              </>
            ) : (
              <>
                <ExternalLink className="h-4 w-4" />
                Tiếp tục thanh toán qua {provider}
              </>
            )}
          </Button>

          <p className="flex items-center justify-center gap-1.5 text-center text-xs text-muted-foreground">
            <ShieldCheck className="h-4 w-4 text-emerald-600" />
            Giao dịch được xác thực chữ ký điện tử và cộng số dư tự động.
          </p>
        </form>
      </div>
    </div>
  )
}
