import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../../api"
import { withRefresh } from "../../onboarding/shop-api"

export type ImportReport = components["schemas"]["ImportReport"]
export type ImportLine = components["schemas"]["Line"]
export type ImportIssue = components["schemas"]["Issue"]

/** Taille maximale d'un fichier, la même que côté serveur. */
export const MAX_IMPORT_BYTES = 2 * 1024 * 1024
export const MAX_IMPORT_ROWS = 2000

export type TemplateResult =
  | { kind: "ok"; blob: Blob }
  /** L'offre de la boutique n'inclut pas l'import. */
  | { kind: "plan" }
  /** Réservé au propriétaire. */
  | { kind: "forbidden" }
  | { kind: "error" }

/**
 * Télécharge le modèle. C'est aussi la façon de savoir si l'offre inclut l'import : le serveur répond 403
 * `plan.feature-unavailable` sinon.
 */
export async function downloadTemplate(shopId: string): Promise<TemplateResult> {
  try {
    const { data, error, response } = await withRefresh(() =>
      api.commerce.GET("/shops/{shopId}/products/import/template.csv", {
        params: { path: { shopId } },
        parseAs: "blob",
      }),
    )
    if (response.ok && data) return { kind: "ok", blob: data as unknown as Blob }
    if (response.status === 403) {
      const code = (error as { code?: string } | undefined)?.code
      return code === "plan.feature-unavailable" ? { kind: "plan" } : { kind: "forbidden" }
    }
  } catch {
    // Pas de réseau : même écran que pour une panne.
  }
  return { kind: "error" }
}

export type ImportResult =
  | { kind: "ok"; report: ImportReport }
  /** Refus du serveur : `code` stable, `details` pour le texte (colonnes, produits restants…). */
  | { kind: "problem"; code: string; details: Record<string, unknown> }
  | { kind: "offline" }
  | { kind: "error" }

/** Envoie le fichier ; `dryRun` : simulation, rien n'est écrit. */
export async function importProducts(shopId: string, file: File, dryRun: boolean): Promise<ImportResult> {
  const form = new FormData()
  form.set("file", file)
  let result
  try {
    result = await withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/products/import", {
        params: { path: { shopId }, query: { dryRun } },
        body: { file: "" },
        bodySerializer: () => form,
      }),
    )
  } catch {
    return { kind: "offline" }
  }
  const { data, error, response } = result
  if (response.ok && data) return { kind: "ok", report: data }
  const problem = (error ?? {}) as { code?: unknown } & Record<string, unknown>
  if (response.status < 500 && typeof problem.code === "string") {
    return { kind: "problem", code: problem.code, details: problem }
  }
  return { kind: "error" }
}
