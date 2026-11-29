"use client"

import { Suspense, useEffect, useState } from "react"
import { useRouter, useSearchParams } from "next/navigation"
import { CheckCircle2, Loader2, XCircle } from "lucide-react"
import { WindowFrame } from "@/components/window-frame"
import { Button } from "@/components/ui/button"
import { getErrorMessage } from "@/lib/api"
import { verifyPaymentReturn, type PaymentVerifyResult } from "@/lib/services"

const currency = new Intl.NumberFormat("vi-VN", {
  style: "currency",
  currency: "VND",
  maximumFractionDigits: 0,
})

function CheckoutResultContent() {
  const router = useRouter()
  const searchParams = useSearchParams()
  const [loading, setLoading] = useState(true)
  const [result, setResult] = useState<PaymentVerifyResult | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const qs = searchParams.toString()
    if (!qs) {
      setError("Không tìm thấy thông tin kết quả thanh toán.")
      setLoading(false)
      return
    }
    verifyPaymentReturn(qs)
      .then((res) => setResult(res))
      .catch((err) => setError(getErrorMessage(err)))
      .finally(() => setLoading(false))
  }, [searchParams])

  return (
    <WindowFrame>
      <div className="flex min-h-[34rem] flex-col items-center justify-center p-8 text-center md:p-10">
        {loading ? (
          <div className="flex flex-col items-center gap-3">
            <Loader2 className="h-10 w-10 animate-spin text-primary" />
            <p className="text-base font-medium text-foreground">
              Đang xác thực giao dịch nạp tiền...
            </p>
          </div>
        ) : error || !result?.success ? (
          <div className="mx-auto flex w-full max-w-md flex-col items-center">
            <div className="flex h-16 w-16 items-center justify-center rounded-full bg-destructive/10 text-destructive">
              <XCircle className="h-9 w-9" />
            </div>
            <h2 className="mt-5 text-2xl font-bold text-foreground">Nạp tiền không thành công</h2>
            <p className="mt-2 text-sm text-muted-foreground">
              {error ?? result?.message ?? "Giao dịch đã bị hủy hoặc thất bại."}
            </p>
            {result && (
              <dl className="mt-6 w-full divide-y divide-border rounded-xl border border-border bg-card p-4 text-left text-sm">
                <div className="flex justify-between py-2">
                  <dt className="text-muted-foreground">Mã đơn</dt>
                  <dd className="font-mono text-xs">{result.orderId}</dd>
                </div>
                <div className="flex justify-between py-2">
                  <dt className="text-muted-foreground">Cổng thanh toán</dt>
                  <dd className="font-semibold">{result.provider}</dd>
                </div>
                <div className="flex justify-between py-2">
                  <dt className="text-muted-foreground">Số tiền</dt>
                  <dd className="font-semibold tabular-nums">{currency.format(result.amount)}</dd>
                </div>
              </dl>
            )}
            <Button className="mt-6 h-11 w-full" onClick={() => router.push("/")}>
              Quay về ví EFEWallet
            </Button>
          </div>
        ) : (
          <div className="mx-auto flex w-full max-w-md flex-col items-center">
            <div className="flex h-16 w-16 items-center justify-center rounded-full bg-emerald-500/10 text-emerald-600">
              <CheckCircle2 className="h-9 w-9" />
            </div>
            <h2 className="mt-5 text-2xl font-bold text-foreground">Nạp tiền thành công!</h2>
            <p className="mt-2 text-sm text-muted-foreground">{result.message}</p>
            <dl className="mt-6 w-full divide-y divide-border rounded-xl border border-border bg-card p-4 text-left text-sm">
              <div className="flex justify-between py-2">
                <dt className="text-muted-foreground">Số tiền đã cộng</dt>
                <dd className="font-bold text-emerald-600 tabular-nums">
                  +{currency.format(result.amount)}
                </dd>
              </div>
              <div className="flex justify-between py-2">
                <dt className="text-muted-foreground">Cổng thanh toán</dt>
                <dd className="font-semibold">{result.provider}</dd>
              </div>
              <div className="flex justify-between py-2">
                <dt className="text-muted-foreground">Mã giao dịch</dt>
                <dd className="font-mono text-xs">{result.orderId}</dd>
              </div>
              <div className="flex justify-between py-2">
                <dt className="text-muted-foreground">Trạng thái</dt>
                <dd className="font-semibold text-emerald-600">{result.status}</dd>
              </div>
            </dl>
            <Button className="mt-6 h-11 w-full" onClick={() => router.push("/")}>
              Quay về ví EFEWallet
            </Button>
          </div>
        )}
      </div>
    </WindowFrame>
  )
}

export default function CheckoutResultPage() {
  return (
    <Suspense fallback={<div className="p-10 text-center text-sm">Đang tải...</div>}>
      <CheckoutResultContent />
    </Suspense>
  )
}
