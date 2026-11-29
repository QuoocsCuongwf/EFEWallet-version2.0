"use client"

import { useEffect, useState } from "react"
import { ArrowLeft, Check, Copy, Loader2, Mail, Shield, UserCheck, Wallet } from "lucide-react"
import { toast } from "sonner"
import { Button } from "@/components/ui/button"
import { getErrorMessage } from "@/lib/api"
import { getProfile, getWalletDetails, type UserProfileData, type WalletDetailsData } from "@/lib/services"

type ProfileScreenProps = {
  onBack: () => void
  onOpenReceive: () => void
}

export function ProfileScreen({ onBack, onOpenReceive }: ProfileScreenProps) {
  const [profile, setProfile] = useState<UserProfileData | null>(null)
  const [wallet, setWallet] = useState<WalletDetailsData | null>(null)
  const [loading, setLoading] = useState(true)
  const [copiedField, setCopiedField] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    setLoading(true)
    Promise.all([getProfile(), getWalletDetails().catch(() => null)])
      .then(([profileData, walletData]) => {
        if (!active) return
        setProfile(profileData)
        setWallet(walletData)
      })
      .catch((error) => {
        if (!active) return
        toast.error(getErrorMessage(error))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [])

  function handleCopy(label: string, value: string) {
    navigator.clipboard?.writeText(value).catch(() => {})
    setCopiedField(label)
    toast.success(`Đã sao chép ${label}`)
    setTimeout(() => setCopiedField(null), 1800)
  }

  const fullName =
    [profile?.firstName, profile?.lastName].filter(Boolean).join(" ") ||
    profile?.email?.split("@")[0] ||
    "Người dùng"

  const initials = fullName
    .split(" ")
    .map((p) => p[0])
    .slice(-2)
    .join("")
    .toUpperCase()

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

      <div className="mx-auto w-full max-w-xl">
        <h2 className="text-2xl font-bold text-foreground">Thông tin cá nhân</h2>
        <p className="mt-1 text-sm text-muted-foreground">
          Quản lý hồ sơ tài khoản, quyền truy cập và thông tin ví điện tử của bạn.
        </p>

        {loading ? (
          <div className="mt-10 flex items-center justify-center gap-2 text-sm text-muted-foreground">
            <Loader2 className="h-4 w-4 animate-spin" />
            Đang tải thông tin cá nhân...
          </div>
        ) : (
          <div className="mt-6 flex flex-col gap-5">
            {/* Profile Hero Card */}
            <div className="flex items-center justify-between rounded-2xl border border-border bg-card p-5">
              <div className="flex items-center gap-4">
                <div className="brand-gradient flex h-14 w-14 items-center justify-center rounded-full text-lg font-bold text-primary-foreground">
                  {initials}
                </div>
                <div>
                  <p className="text-lg font-semibold text-foreground">{fullName}</p>
                  <p className="flex items-center gap-1.5 text-sm text-muted-foreground">
                    <Mail className="h-3.5 w-3.5" />
                    {profile?.email}
                  </p>
                </div>
              </div>
              <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/10 px-3 py-1 text-xs font-semibold text-emerald-600">
                <UserCheck className="h-3.5 w-3.5" />
                {profile?.enabled ? "Đang hoạt động" : "Tạm khóa"}
              </span>
            </div>

            {/* Account Details */}
            <div className="rounded-2xl border border-border bg-card p-5">
              <h3 className="flex items-center gap-2 text-sm font-semibold text-foreground">
                <Shield className="h-4 w-4 text-primary" />
                Thông tin tài khoản
              </h3>
              <dl className="mt-4 divide-y divide-border text-sm">
                <div className="flex items-center justify-between py-2.5">
                  <dt className="text-muted-foreground">Họ và tên</dt>
                  <dd className="font-medium text-foreground">{fullName}</dd>
                </div>
                <div className="flex items-center justify-between py-2.5">
                  <dt className="text-muted-foreground">Email</dt>
                  <dd className="font-medium text-foreground">{profile?.email ?? "-"}</dd>
                </div>
                <div className="flex items-center justify-between py-2.5">
                  <dt className="text-muted-foreground">Mã người dùng</dt>
                  <dd className="flex items-center gap-2 font-mono text-xs text-foreground">
                    <span>{profile?.id ?? "-"}</span>
                    {profile?.id && (
                      <button
                        type="button"
                        onClick={() => handleCopy("mã người dùng", profile.id)}
                        className="text-muted-foreground hover:text-foreground"
                        aria-label="Sao chép mã người dùng"
                      >
                        {copiedField === "mã người dùng" ? (
                          <Check className="h-3.5 w-3.5 text-emerald-600" />
                        ) : (
                          <Copy className="h-3.5 w-3.5" />
                        )}
                      </button>
                    )}
                  </dd>
                </div>
                <div className="flex items-center justify-between py-2.5">
                  <dt className="text-muted-foreground">Vai trò</dt>
                  <dd className="flex flex-wrap gap-1.5">
                    {(profile?.roles?.length ? profile.roles : ["USER"]).map((role) => (
                      <span
                        key={role}
                        className="rounded-md bg-primary/10 px-2 py-0.5 text-xs font-semibold text-primary"
                      >
                        {role}
                      </span>
                    ))}
                  </dd>
                </div>
              </dl>
            </div>

            {/* Linked Wallet Info */}
            <div className="rounded-2xl border border-border bg-card p-5">
              <div className="flex items-center justify-between">
                <h3 className="flex items-center gap-2 text-sm font-semibold text-foreground">
                  <Wallet className="h-4 w-4 text-primary" />
                  Ví điện tử liên kết
                </h3>
                <Button variant="outline" size="sm" onClick={onOpenReceive}>
                  Mã nhận tiền
                </Button>
              </div>
              <dl className="mt-4 divide-y divide-border text-sm">
                <div className="flex items-center justify-between py-2.5">
                  <dt className="text-muted-foreground">Địa chỉ ví</dt>
                  <dd className="flex items-center gap-2 font-mono text-xs text-foreground">
                    <span>{wallet?.walletAddress ?? "-"}</span>
                    {wallet?.walletAddress && (
                      <button
                        type="button"
                        onClick={() => handleCopy("địa chỉ ví", wallet.walletAddress!)}
                        className="text-muted-foreground hover:text-foreground"
                        aria-label="Sao chép địa chỉ ví"
                      >
                        {copiedField === "địa chỉ ví" ? (
                          <Check className="h-3.5 w-3.5 text-emerald-600" />
                        ) : (
                          <Copy className="h-3.5 w-3.5" />
                        )}
                      </button>
                    )}
                  </dd>
                </div>
                <div className="flex items-center justify-between py-2.5">
                  <dt className="text-muted-foreground">Trạng thái ví</dt>
                  <dd className="font-semibold text-emerald-600">{wallet?.status ?? "ACTIVATE"}</dd>
                </div>
                <div className="flex items-center justify-between py-2.5">
                  <dt className="text-muted-foreground">Ngày tạo ví</dt>
                  <dd className="text-foreground">
                    {wallet?.createAt
                      ? new Date(wallet.createAt).toLocaleString("vi-VN")
                      : "-"}
                  </dd>
                </div>
              </dl>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
