import { api } from "../api"
import { withRefresh } from "../onboarding/shop-api"

export type ExportKind = "sales" | "invoices"

export type ExportFailure =
  | "errors.generic"
  | "errors.offline"
  | "errors.period"
  | "errors.tooLarge"
  | "errors.plan"
  | "errors.ownerOnly"
  | "errors.reauthentication"

export type ExportResult = { kind: "ok"; blob: Blob } | { kind: "failure"; message: ExportFailure }

const PATHS = {
  sales: "/shops/{shopId}/exports/sales.csv",
  invoices: "/shops/{shopId}/exports/invoices.csv",
} as const

const FAILURES: Record<string, ExportFailure> = {
  "export.invalid-period": "errors.period",
  "export.too-large": "errors.tooLarge",
  "plan.feature-unavailable": "errors.plan",
  "auth.forbidden": "errors.ownerOnly",
  "auth.reauthentication-required": "errors.reauthentication",
}

/** Fichier CSV des ventes ou des factures de la période, réservé au propriétaire avec une connexion récente. */
export async function downloadExport(
  shopId: string,
  kind: ExportKind,
  query: { from: string; to: string; lang: string },
): Promise<ExportResult> {
  let result
  try {
    result = await withRefresh(() =>
      api.commerce.GET(PATHS[kind], { params: { path: { shopId }, query }, parseAs: "blob" }),
    )
  } catch {
    return { kind: "failure", message: "errors.offline" }
  }
  const { data, error, response } = result
  if (response.ok && data) return { kind: "ok", blob: data as unknown as Blob }
  const code = (error as { code?: string } | undefined)?.code
  return { kind: "failure", message: FAILURES[code ?? ""] ?? "errors.generic" }
}

export function saveFile(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement("a")
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}
