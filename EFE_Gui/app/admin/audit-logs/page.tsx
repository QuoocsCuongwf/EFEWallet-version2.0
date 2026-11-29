"use client"

import { Fragment, useEffect, useState } from "react"
import {
  getAuthAuditLogs,
  getWalletAuditLogs,
  type AdminAuditLog,
} from "@/lib/admin-services"

export default function AdminAuditLogsPage() {
  const [logs, setLogs] = useState<AdminAuditLog[]>([])
  const [error, setError] = useState("")

  useEffect(() => {
    let active = true
    Promise.all([getAuthAuditLogs(), getWalletAuditLogs()])
      .then(([auth, wallet]) => {
        if (active) setLogs([...auth.content, ...wallet.content]
          .sort((left, right) => right.createdAt.localeCompare(left.createdAt)))
      })
      .catch(() => { if (active) setError("Could not load audit logs from both services.") })
    return () => { active = false }
  }, [])

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold">Audit logs</h1>
        <p className="mt-1 text-sm text-muted-foreground">Read-only record of administrative changes.</p>
      </div>
      {error && <p role="alert" className="rounded border border-destructive/40 p-3 text-sm">{error}</p>}
      <div className="overflow-x-auto rounded-lg border bg-background p-4">
        <table className="w-full text-left text-sm">
          <thead><tr className="border-b text-muted-foreground">
            <th className="p-2">Time</th><th className="p-2">Admin</th><th className="p-2">Action</th><th className="p-2">Target</th><th className="p-2">Reason</th><th className="p-2">IP</th>
          </tr></thead>
          <tbody>{logs.map((log) => (
            <Fragment key={log.id}>
              <tr className="border-b">
                <td className="whitespace-nowrap p-2">{new Date(log.createdAt).toLocaleString()}</td>
                <td className="max-w-40 break-all p-2">{log.adminUserId}</td>
                <td className="p-2">{log.action}</td>
                <td className="p-2">{log.targetType}: {log.targetId}</td>
                <td className="max-w-64 p-2">{log.reason || "—"}</td>
                <td className="p-2">{log.ipAddress || "—"}</td>
              </tr>
              <tr className="border-b last:border-0">
                <td colSpan={6} className="px-2 pb-3">
                  <details>
                    <summary className="cursor-pointer text-xs text-muted-foreground">Before / after state</summary>
                    <pre className="mt-2 overflow-x-auto whitespace-pre-wrap text-xs">
                      Before: {log.beforeState || "—"}{"\n"}After: {log.afterState || "—"}
                    </pre>
                  </details>
                </td>
              </tr>
            </Fragment>
          ))}</tbody>
        </table>
        {logs.length === 0 && !error && <p className="p-3 text-sm text-muted-foreground">No audit records found.</p>}
      </div>
    </div>
  )
}
