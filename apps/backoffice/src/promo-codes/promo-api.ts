import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { AuthError, call, type Result } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type PromoCode = components["schemas"]["PromoCodeResponse"]
export type PromoCodeRequest = components["schemas"]["PromoCodeRequest"]
export type PromoStatus = PromoCode["status"]

/** Filtres de la liste : l'API les attend en minuscules. */
export const FILTERS = ["all", "active", "scheduled", "expired", "inactive"] as const
export type Filter = (typeof FILTERS)[number]

/** Le contrat ne décrit pas toujours le corps des réponses de succès : on le relit ici. */
const typed =
  <T>(run: () => Promise<unknown>) =>
  () =>
    run() as Promise<Result<T>>

const ids = (shopId: string, promoCodeId: string) => ({ params: { path: { shopId, promoCodeId } } })

export function listPromoCodes(shopId: string, filter: Filter) {
  return call(
    typed<PromoCode[]>(() =>
      withRefresh(() =>
        api.commerce.GET("/shops/{shopId}/promo-codes", {
          params: { path: { shopId }, query: { status: filter === "all" ? undefined : filter } },
        }),
      ),
    ),
  )
}

export function createPromoCode(shopId: string, body: PromoCodeRequest) {
  return call(
    typed<PromoCode>(() =>
      withRefresh(() => api.commerce.POST("/shops/{shopId}/promo-codes", { params: { path: { shopId } }, body })),
    ),
  )
}

/** Remplace les réglages ; `If-Match` porte la version lue, l'API refuse (promo.conflict) si le code a changé. */
export function updatePromoCode(shopId: string, promoCodeId: string, version: number, body: PromoCodeRequest) {
  return call(
    typed<PromoCode>(() =>
      withRefresh(() =>
        api.commerce.PUT("/shops/{shopId}/promo-codes/{promoCodeId}", {
          params: { path: { shopId, promoCodeId }, header: { "If-Match": `"${version}"` } },
          body,
        }),
      ),
    ),
  )
}

async function action(method: "activate" | "deactivate", shopId: string, promoCodeId: string) {
  await call(async () => {
    const result = await withRefresh(() =>
      api.commerce.POST(`/shops/{shopId}/promo-codes/{promoCodeId}/${method}`, ids(shopId, promoCodeId)),
    )
    return { ...result, data: result.response.ok ? true : undefined } as Result<true>
  })
}

export const activatePromoCode = (shopId: string, promoCodeId: string) => action("activate", shopId, promoCodeId)
export const deactivatePromoCode = (shopId: string, promoCodeId: string) => action("deactivate", shopId, promoCodeId)

/** Supprime un code jamais utilisé ; 409 promo.in-use sinon. L'API répond 204 sans corps. */
export async function deletePromoCode(shopId: string, promoCodeId: string) {
  await call(async () => {
    const result = await withRefresh(() =>
      api.commerce.DELETE("/shops/{shopId}/promo-codes/{promoCodeId}", ids(shopId, promoCodeId)),
    )
    return { ...result, data: result.response.ok ? true : undefined } as Result<true>
  })
}

/** Code de refus de l'API, ou null (réseau, serveur). */
export function problemCode(error: unknown) {
  return error instanceof AuthError && error.failure.kind === "problem" ? error.failure.code : null
}

/** Champs refusés par promo.invalid. */
export function problemFields(error: unknown) {
  return error instanceof AuthError && error.failure.kind === "problem" ? (error.failure.fields ?? []) : []
}

export const CODE_PATTERN = /^[A-Z0-9-]{3,32}$/

/** Saisie du code : majuscules, sans espace ni caractère hors A–Z, 0–9 et tiret. */
export const normalizeCode = (input: string) => input.toUpperCase().replace(/[^A-Z0-9-]/g, "")

const pad = (n: number) => String(n).padStart(2, "0")

/** Valeur d'un champ « datetime-local » (heure du navigateur) → ISO 8601 avec le décalage du navigateur. */
export function toIso(local: string): string | undefined {
  if (!local) return undefined
  const date = new Date(local)
  if (Number.isNaN(date.getTime())) return undefined
  const offset = -date.getTimezoneOffset()
  const sign = offset < 0 ? "-" : "+"
  return (
    `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}` +
    `T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}` +
    `${sign}${pad(Math.floor(Math.abs(offset) / 60))}:${pad(Math.abs(offset) % 60)}`
  )
}

/** ISO 8601 de l'API → valeur d'un champ « datetime-local » (heure du navigateur). */
export function fromIso(iso?: string): string {
  if (!iso) return ""
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return ""
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}
