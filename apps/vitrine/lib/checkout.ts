import type { CommerceComponents as components } from "@butiki/api-client"
import { intlPhone } from "@butiki/ui/lib/countries"

export type PlacedOrder = components["schemas"]["PlacedOrderResponse"]

export type Reception = "HOME" | "PICKUP"

/** Ce que le client a saisi à l'étape Livraison, gardé le temps de la visite. */
export interface CheckoutDraft {
  name: string
  phone: string
  method: Reception
  area: string
  district: string
  landmark: string
  smsMarketingConsent: boolean
}

export const emptyDraft = (): CheckoutDraft => ({
  name: "",
  phone: "",
  method: "HOME",
  area: "",
  district: "",
  landmark: "",
  smsMarketingConsent: false,
})

const draftKey = (slug: string) => `butiki.commande.${slug}`
const keyKey = (slug: string) => `butiki.commande.cle.${slug}`
const receiptKey = (slug: string) => `butiki.commande.accuse.${slug}`

function read(key: string) {
  try {
    return window.sessionStorage.getItem(key)
  } catch {
    // Stockage indisponible : on repart de zéro, rien de grave.
    return null
  }
}

function write(key: string, value: string | null) {
  try {
    if (value === null) window.sessionStorage.removeItem(key)
    else window.sessionStorage.setItem(key, value)
  } catch {
    // Navigation privée pleine : la valeur reste valable pour cet écran seulement.
  }
}

export function loadDraft(slug: string): CheckoutDraft {
  try {
    const raw = read(draftKey(slug))
    if (raw) return { ...emptyDraft(), ...(JSON.parse(raw) as Partial<CheckoutDraft>) }
  } catch {
    // Contenu illisible : brouillon vide.
  }
  return emptyDraft()
}

export function storeDraft(slug: string, draft: CheckoutDraft) {
  write(draftKey(slug), JSON.stringify(draft))
}

/**
 * Clé d'idempotence de la commande en cours : la même tant que la commande n'est pas passée, pour qu'un clic
 * répété ou un renvoi après une coupure ne crée pas deux commandes.
 */
export function idempotencyKey(slug: string): string {
  const existing = read(keyKey(slug))
  if (existing) return existing
  const key = crypto.randomUUID()
  write(keyKey(slug), key)
  return key
}

/** Une nouvelle clé pour la prochaine commande (ou quand la précédente a été refusée). */
export function renewIdempotencyKey(slug: string) {
  write(keyKey(slug), null)
}

/** Commande passée : l'accusé est gardé pour l'écran de confirmation, brouillon et clé sont renouvelés. */
export function finishOrder(slug: string, order: PlacedOrder) {
  write(receiptKey(slug), JSON.stringify(order))
  write(draftKey(slug), null)
  renewIdempotencyKey(slug)
}

export function loadReceipt(slug: string): PlacedOrder | null {
  try {
    const raw = read(receiptKey(slug))
    return raw ? (JSON.parse(raw) as PlacedOrder) : null
  } catch {
    return null
  }
}

export type PhoneProblem = "format" | "mobile"

const SEPARATORS = /[\s.\-()\u00a0]/g

/**
 * Téléphone au format international (+2250712345678), mêmes règles que Commerce : saisie avec espaces, points ou
 * tirets, préfixe +225 ou 00225, ou 0 suivi de 9 chiffres. En Côte d'Ivoire, seuls les mobiles (01, 05, 07) sont
 * acceptés. Les autres pays suivent le format international général.
 *
 * `phoneError` de @butiki/ui ne convient pas ici : il tronque la saisie à la longueur du pays courant, donc
 * accepterait « 07123456789 ».
 */
export function checkPhone(
  input: string,
): { phone: string; problem?: undefined } | { phone?: undefined; problem: PhoneProblem } {
  const compact = input.trim().replace(SEPARATORS, "")
  let number = compact
  if (compact.startsWith("00")) number = `+${compact.slice(2)}`
  else if (/^0\d{9}$/.test(compact)) number = `+225${compact}`
  if (number.startsWith("+225")) {
    const national = number.slice(4)
    if (!/^\d{10}$/.test(national)) return { problem: "format" }
    return /^0[157]/.test(national) ? { phone: number } : { problem: "mobile" }
  }
  return /^\+[1-9]\d{7,14}$/.test(number) ? { phone: number } : { problem: "format" }
}

/** Numéro pour l'affichage : « +225 07 12 34 56 78 » en Côte d'Ivoire, tel quel ailleurs. */
export function displayPhone(phone: string) {
  return phone.startsWith("+225") ? intlPhone(phone.slice(4)) : phone
}

export interface DraftErrors {
  name?: true
  phone?: PhoneProblem
  area?: true
  district?: true
}

/** Les champs à corriger ; objet vide si l'étape Livraison est complète. */
export function validateDraft(draft: CheckoutDraft): DraftErrors {
  const errors: DraftErrors = {}
  const name = clean(draft.name)
  if (name.length < 2 || name.length > 80) errors.name = true
  const phone = checkPhone(draft.phone)
  if (phone.problem) errors.phone = phone.problem
  if (draft.method === "HOME") {
    if (!clean(draft.area)) errors.area = true
    const district = clean(draft.district)
    if (!district || district.length > 80) errors.district = true
  }
  return errors
}

/** Sans espaces autour ni caractères de contrôle, comme côté serveur. */
// eslint-disable-next-line no-control-regex
export const clean = (value: string) => value.replace(/[\u0000-\u001f\u007f-\u009f]/g, "").trim()
