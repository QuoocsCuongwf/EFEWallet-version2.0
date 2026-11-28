"use client"

import { api, requestWithRetry } from "@/lib/api"

export type AdminPage<T> = {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  last: boolean
}

export type AdminUser = {
  id: string
  email: string
  firstName: string
  lastName: string
  enabled: boolean
  createdAt: string
  updatedAt?: string
  roles: string[]
  permissions: string[]
}

export type AdminRole = {
  id: string
  name: string
  permissions: AdminPermission[]
}

export type AdminPermission = { id: string; name: string }

export type AdminWallet = {
  id: string
  userId: string
  walletAddress: string
  balance: number | string
  status: "ACTIVATE" | "LOCKED"
  lockedReason?: string
  lockedBy?: string
  lockedAt?: string
  createdAt: string
  updatedAt?: string
}

export type AdminWalletDetail = {
  wallet: AdminWallet
  recentTransactions: AdminTransaction[]
}

export type AdminTransaction = {
  id: string
  fromUserId: string
  fromWallet: string
  toUserId: string
  toWallet: string
  idempotencyKey: string
  type: string
  status: string
  amount: number | string
  fee?: number | string
  currency?: string
  description?: string
  externalTransactionId?: string
  relatedTransactionId?: string
  createdAt: string
  updatedAt?: string
}

export type AdminTransactionAggregate = {
  type: string
  status: string
  count: number
  totalAmount: number | string
}

export type AdminAuditLog = {
  id: string
  adminUserId: string
  action: string
  targetType: string
  targetId: string
  reason?: string
  beforeState?: string
  afterState?: string
  ipAddress?: string
  createdAt: string
}

export async function getAdminStats() {
  const [users, wallets] = await Promise.all([
    api.get("/api/v1/admin/auth/stats"),
    api.get("/api/v1/admin/wallet/stats"),
  ])
  return { users: users.data, wallets: wallets.data }
}

export async function getAdminTransactionAnalytics() {
  const { data } = await api.get<{
    last24Hours: AdminTransactionAggregate[]
    last7Days: AdminTransactionAggregate[]
    last30Days: AdminTransactionAggregate[]
  }>("/api/v1/admin/wallet/stats/transaction-analytics")
  return data
}

export async function getAdminTopWallets() {
  const { data } = await api.get<AdminPage<AdminWallet>>("/api/v1/admin/wallet/stats/top-wallets")
  return data
}

export async function getAdminUsers(params: {
  keyword?: string
  enabled?: boolean
  role?: string
  page?: number
  size?: number
}) {
  const { data } = await api.get<AdminPage<AdminUser>>("/api/v1/admin/auth/users", { params })
  return data
}

export async function getAdminUser(id: string) {
  const { data } = await api.get<AdminUser>(`/api/v1/admin/auth/users/${id}`)
  return data
}

export async function createAdminUser(input: {
  email: string
  password: string
  firstName: string
  lastName: string
  roleIds?: string[]
}) {
  const { data } = await api.post<AdminUser>("/api/v1/admin/auth/users", input)
  return data
}

export async function setAdminUserStatus(id: string, enabled: boolean, reason: string) {
  const { data } = await api.patch<AdminUser>(`/api/v1/admin/auth/users/${id}/status`, { enabled, reason })
  return data
}

export async function setAdminUserRoles(id: string, roleIds: string[], reason: string) {
  const { data } = await api.put<AdminUser>(`/api/v1/admin/auth/users/${id}/roles`, { roleIds, reason })
  return data
}

export async function getAdminRoles() {
  const { data } = await api.get<AdminRole[]>("/api/v1/admin/auth/roles")
  return data
}

export async function getAdminPermissions() {
  const { data } = await api.get<AdminPermission[]>("/api/v1/admin/auth/permissions")
  return data
}

export async function saveAdminRole(
  input: { name: string; permissionIds: string[]; reason?: string },
  id?: string,
) {
  const { data } = id
    ? await api.put<AdminRole>(`/api/v1/admin/auth/roles/${id}`, input)
    : await api.post<AdminRole>("/api/v1/admin/auth/roles", input)
  return data
}

export async function deleteAdminRole(id: string) {
  await api.delete(`/api/v1/admin/auth/roles/${id}`)
}

export async function getAdminWallets(params: {
  walletAddress?: string
  userId?: string
  status?: string
  minBalance?: string
  maxBalance?: string
  page?: number
  size?: number
}) {
  const { data } = await api.get<AdminPage<AdminWallet>>("/api/v1/admin/wallet/wallets", { params })
  return data
}

export async function getAdminWalletByUser(userId: string) {
  const { data } = await api.get<AdminWallet>(`/api/v1/admin/wallet/wallets/by-user/${userId}`)
  return data
}

export async function getAdminWalletDetail(id: string) {
  const { data } = await api.get<AdminWalletDetail>(`/api/v1/admin/wallet/wallets/${id}`)
  return data
}

export async function setAdminWalletStatus(id: string, status: "ACTIVATE" | "LOCKED", reason: string) {
  const { data } = await api.patch<AdminWallet>(`/api/v1/admin/wallet/wallets/${id}/status`, { status, reason })
  return data
}

async function postFinancial<T>(path: string, body: unknown) {
  const key = crypto.randomUUID()
  return requestWithRetry<T>({
    url: path,
    method: "POST",
    headers: { "Idempotency-Key": key },
    data: body,
  }, { retries: 2 })
}

export async function depositToWallet(id: string, input: {
  amount: number
  description: string
  externalTransactionId?: string
}) {
  return postFinancial<AdminTransaction>(`/api/v1/admin/wallet/wallets/${id}/deposit`, input)
}

export async function withdrawFromWallet(id: string, input: {
  amount: number
  description: string
  externalTransactionId?: string
}) {
  return postFinancial<AdminTransaction>(`/api/v1/admin/wallet/wallets/${id}/withdraw`, input)
}

export async function adjustWallet(id: string, input: {
  amount: number
  direction: "CREDIT" | "DEBIT"
  description: string
}) {
  return postFinancial<AdminTransaction>(`/api/v1/admin/wallet/wallets/${id}/adjust`, input)
}

export async function getAdminTransactions(params: {
  status?: string
  type?: string
  userId?: string
  walletAddress?: string
  fromDate?: string
  toDate?: string
  minAmount?: string
  maxAmount?: string
  page?: number
  size?: number
}) {
  const { data } = await api.get<AdminPage<AdminTransaction>>("/api/v1/admin/wallet/transactions", { params })
  return data
}

export async function getAdminTransaction(id: string) {
  const { data } = await api.get<AdminTransaction>(`/api/v1/admin/wallet/transactions/${id}`)
  return data
}

export async function reverseAdminTransaction(id: string, reason: string) {
  return postFinancial<AdminTransaction>(`/api/v1/admin/wallet/transactions/${id}/reverse`, { reason })
}

export async function getAuthAuditLogs(page = 0, size = 20) {
  const { data } = await api.get<AdminPage<AdminAuditLog>>("/api/v1/admin/auth/audit-logs", {
    params: { page, size },
  })
  return data
}

export async function getWalletAuditLogs(page = 0, size = 20) {
  const { data } = await api.get<AdminPage<AdminAuditLog>>("/api/v1/admin/wallet/audit-logs", {
    params: { page, size },
  })
  return data
}
