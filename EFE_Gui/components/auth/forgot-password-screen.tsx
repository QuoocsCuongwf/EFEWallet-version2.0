"use client"

import { useEffect, useState, type FormEvent } from "react"
import { ArrowLeft, Eye, EyeOff, KeyRound, Loader2 } from "lucide-react"
import { toast } from "sonner"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { BrandPanel } from "@/components/brand-panel"
import { OtpInput } from "@/components/otp-input"
import { getErrorMessage } from "@/lib/api"
import { requestOtp, resetPassword } from "@/lib/services"

const RESEND_SECONDS = 60

type ForgotPasswordScreenProps = {
  onSuccess: (email: string) => void
  onBackToLogin: () => void
}

export function ForgotPasswordScreen({ onSuccess, onBackToLogin }: ForgotPasswordScreenProps) {
  const [step, setStep] = useState<"email" | "reset">("email")
  const [email, setEmail] = useState("")
  const [otp, setOtp] = useState("")
  const [newPassword, setNewPassword] = useState("")
  const [confirmPassword, setConfirmPassword] = useState("")
  const [showPassword, setShowPassword] = useState(false)
  const [loading, setLoading] = useState(false)
  const [resending, setResending] = useState(false)
  const [cooldown, setCooldown] = useState(0)

  useEffect(() => {
    if (cooldown <= 0) return
    const id = setInterval(() => setCooldown((c) => Math.max(0, c - 1)), 1000)
    return () => clearInterval(id)
  }, [cooldown])

  async function handleRequestOtp(e: FormEvent) {
    e.preventDefault()
    if (loading) return
    const trimmedEmail = email.trim()
    if (!trimmedEmail) {
      toast.error("Vui lòng nhập email đã đăng ký.")
      return
    }
    setLoading(true)
    try {
      await requestOtp({ action: "FORGOT_PASSWORD", email: trimmedEmail })
      setEmail(trimmedEmail)
      setCooldown(RESEND_SECONDS)
      setStep("reset")
      toast.success("Mã OTP đặt lại mật khẩu đã được gửi đến email của bạn.")
    } catch (error) {
      toast.error(getErrorMessage(error))
    } finally {
      setLoading(false)
    }
  }

  async function handleResendOtp() {
    if (resending || cooldown > 0) return
    setResending(true)
    try {
      await requestOtp({ action: "FORGOT_PASSWORD", email })
      setCooldown(RESEND_SECONDS)
      toast.success("Đã gửi lại mã OTP mới.")
    } catch (error) {
      toast.error(getErrorMessage(error))
    } finally {
      setResending(false)
    }
  }

  async function handleResetPassword(e: FormEvent) {
    e.preventDefault()
    if (loading) return
    if (otp.length !== 6) {
      toast.error("Vui lòng nhập đủ 6 chữ số OTP.")
      return
    }
    if (newPassword.length < 6) {
      toast.error("Mật khẩu mới phải có ít nhất 6 ký tự.")
      return
    }
    if (newPassword !== confirmPassword) {
      toast.error("Mật khẩu xác nhận không khớp.")
      return
    }

    setLoading(true)
    try {
      await resetPassword({ email, otpCode: otp, newPassword })
      toast.success("Đặt lại mật khẩu thành công! Vui lòng đăng nhập.")
      onSuccess(email)
    } catch (error) {
      toast.error(getErrorMessage(error))
      setOtp("")
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="grid md:grid-cols-[1.1fr_1fr]">
      <BrandPanel />
      <div className="flex flex-col justify-center p-8 md:p-10">
        <div className="mx-auto w-full max-w-sm">
          <button
            type="button"
            onClick={step === "reset" ? () => setStep("email") : onBackToLogin}
            className="mb-6 inline-flex items-center gap-1.5 text-sm font-medium text-muted-foreground hover:text-foreground"
          >
            <ArrowLeft className="h-4 w-4" />
            {step === "reset" ? "Đổi email khác" : "Quay lại đăng nhập"}
          </button>

          <div className="mb-4 flex h-12 w-12 items-center justify-center rounded-xl bg-accent text-accent-foreground">
            <KeyRound className="h-6 w-6" aria-hidden="true" />
          </div>

          <h2 className="text-2xl font-bold text-foreground">Quên mật khẩu</h2>
          <p className="mt-1 text-sm text-muted-foreground">
            {step === "email"
              ? "Nhập email đã đăng ký để nhận mã OTP khôi phục mật khẩu."
              : `Nhập mã OTP 6 số đã gửi đến ${email} cùng mật khẩu mới.`}
          </p>

          {step === "email" ? (
            <form onSubmit={handleRequestOtp} className="mt-6 flex flex-col gap-4">
              <div className="flex flex-col gap-2">
                <Label htmlFor="forgot-email">Email</Label>
                <Input
                  id="forgot-email"
                  type="email"
                  required
                  autoComplete="email"
                  placeholder="ban@email.com"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                />
              </div>

              <Button type="submit" disabled={loading} className="mt-2 h-11 w-full text-base">
                {loading ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" />
                    Đang gửi mã OTP...
                  </>
                ) : (
                  "Gửi mã OTP"
                )}
              </Button>
            </form>
          ) : (
            <form onSubmit={handleResetPassword} className="mt-6 flex flex-col gap-4">
              <div className="flex flex-col gap-2">
                <Label>Mã xác thực OTP</Label>
                <OtpInput value={otp} onChange={setOtp} disabled={loading} />
              </div>

              <div className="flex flex-col gap-2">
                <Label htmlFor="forgot-new-password">Mật khẩu mới</Label>
                <div className="relative">
                  <Input
                    id="forgot-new-password"
                    type={showPassword ? "text" : "password"}
                    required
                    autoComplete="new-password"
                    placeholder="Tối thiểu 6 ký tự"
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    className="pr-10"
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword((v) => !v)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-muted-foreground hover:text-foreground"
                    aria-label={showPassword ? "Ẩn mật khẩu" : "Hiện mật khẩu"}
                  >
                    {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
              </div>

              <div className="flex flex-col gap-2">
                <Label htmlFor="forgot-confirm-password">Xác nhận mật khẩu mới</Label>
                <Input
                  id="forgot-confirm-password"
                  type={showPassword ? "text" : "password"}
                  required
                  autoComplete="new-password"
                  placeholder="Nhập lại mật khẩu mới"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                />
              </div>

              <Button
                type="submit"
                disabled={loading || otp.length !== 6}
                className="mt-2 h-11 w-full text-base"
              >
                {loading ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" />
                    Đang đặt lại mật khẩu...
                  </>
                ) : (
                  "Đặt lại mật khẩu"
                )}
              </Button>

              <p className="text-center text-xs text-muted-foreground">
                Chưa nhận được mã?{" "}
                {cooldown > 0 ? (
                  <span className="tabular-nums">Gửi lại sau {cooldown}s</span>
                ) : (
                  <button
                    type="button"
                    onClick={handleResendOtp}
                    disabled={resending}
                    className="font-semibold text-primary hover:underline disabled:opacity-50"
                  >
                    {resending ? "Đang gửi..." : "Gửi lại mã OTP"}
                  </button>
                )}
              </p>
            </form>
          )}
        </div>
      </div>
    </div>
  )
}
