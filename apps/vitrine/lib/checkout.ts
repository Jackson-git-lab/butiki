import type { CommerceComponents as components } from "@butiki/api-client"
import { COUNTRIES, examplePhone, formatPhone, intlPhone, type Country } from "@butiki/ui/lib/countries"

export type PlacedOrder = components["schemas"]["PlacedOrderResponse"]
export type BuyerAddress = components["schemas"]["BuyerAddress"]

/**
 * Version du libellé de la case « offres par SMS » (clés payment.smsConsent et payment.smsConsentHint), envoyée avec
 * la commande comme preuve de ce que le client a accepté. À changer dès que l'un de ces textes change ; un test
 * épingle les textes pour l'imposer.
 */
export const SMS_CONSENT_VERSION = "2026-12.2"

export type Reception = "HOME" | "PICKUP"

/** Ce que le client a saisi à l'étape Livraison, gardé le temps de la visite. */
export interface CheckoutDraft {
  name: string
  phone: string
  method: Reception
  /** Point de retrait choisi ; absent tant que le client n'a pas choisi. */
  pickupPointId?: string
  area: string
  district: string
  landmark: string
  smsMarketingConsent: boolean
  /** Moyen de paiement choisi ; absent : le premier proposé. */
  payment?: "WAVE" | "CASH_ON_DELIVERY"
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

/**
 * Commande passée : l'accusé est gardé pour les écrans suivants, la clé est renouvelée. Tant qu'elle reste à payer en
 * ligne, le brouillon est gardé pour pouvoir commander autrement.
 */
export function finishOrder(slug: string, order: PlacedOrder) {
  write(receiptKey(slug), JSON.stringify(order))
  if (order.nextAction !== "PAY") clearDraft(slug)
  renewIdempotencyKey(slug)
}

export function clearDraft(slug: string) {
  write(draftKey(slug), null)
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

/** Pays où le numéro national se compose avec un 0 en tête, absent du format international. */
const TRUNK_ZERO = new Set(["SL", "UG"])

const findCountry = (code: string) => COUNTRIES.find((c) => c.code === code)

/** Le numéro national saisi sans indicatif, tel qu'il suit l'indicatif ; `null` s'il n'en a pas la forme. */
function nationalNumber(digits: string, country: Country) {
  // En Côte d'Ivoire, les 10 chiffres commencent par 0 et le gardent à l'international.
  if (country.code === "CI") return /^0\d{9}$/.test(digits) ? digits : null
  if (TRUNK_ZERO.has(country.code) && digits.startsWith("0")) {
    return digits.length === country.digits + 1 ? digits.slice(1) : null
  }
  return digits.length === country.digits ? digits : null
}

/**
 * Téléphone au format international (+2250712345678) : saisie avec espaces, points ou tirets, préfixe « + » ou
 * « 00 », ou numéro national du pays de la boutique. Les numéros ivoiriens suivent les mêmes règles que Commerce
 * (mobiles 01, 05, 07) ; ceux du pays de la boutique doivent avoir sa longueur ; les autres suivent le format
 * international général. Le serveur décide.
 *
 * `phoneError` de @butiki/ui ne convient pas ici : il tronque la saisie à la longueur du pays, donc accepterait
 * « 07123456789 ».
 */
export function checkPhone(
  input: string,
  countryCode: string,
): { phone: string; problem?: undefined } | { phone?: undefined; problem: PhoneProblem } {
  const home = findCountry(countryCode)
  const compact = input.trim().replace(SEPARATORS, "")
  let number = compact
  if (compact.startsWith("00")) number = `+${compact.slice(2)}`
  else if (home && /^\d+$/.test(compact)) {
    const national = nationalNumber(compact, home)
    if (national) number = `+${home.dial}${national}`
  }
  if (number.startsWith("+225")) {
    const national = number.slice(4)
    if (!/^\d{10}$/.test(national)) return { problem: "format" }
    return /^0[157]/.test(national) ? { phone: number } : { problem: "mobile" }
  }
  if (!/^\+[1-9]\d{7,14}$/.test(number)) return { problem: "format" }
  if (home && number.startsWith(`+${home.dial}`) && number.length !== home.dial.length + 1 + home.digits) {
    return { problem: "format" }
  }
  return { phone: number }
}

/** Numéro pour l'affichage : groupé comme dans le pays de la boutique (« +221 77 123 45 67 »), tel quel ailleurs. */
export function displayPhone(phone: string, countryCode: string) {
  const home = findCountry(countryCode)
  const prefix = home && `+${home.dial}`
  return home && prefix && phone.startsWith(prefix) ? intlPhone(phone.slice(prefix.length), home) : phone
}

/** Longueur et exemple du numéro national, pour le message d'erreur. */
export function phoneHint(countryCode: string) {
  const home = findCountry(countryCode) ?? COUNTRIES[0]!
  return { digits: home.digits, example: formatPhone(examplePhone(home), home) }
}

export interface DraftErrors {
  name?: true
  phone?: PhoneProblem
  area?: true
  district?: true
  pickupPoint?: true
}

/** Le point où retirer la commande : le seul proposé, sinon celui que le client a choisi. */
export function chosenPickupPoint<T extends { id: string }>(draft: CheckoutDraft, points: T[]): T | undefined {
  return points.length === 1 ? points[0] : points.find((point) => point.id === draft.pickupPointId)
}

/** Les champs à corriger ; objet vide si l'étape Livraison est complète. */
export function validateDraft(
  draft: CheckoutDraft,
  countryCode: string,
  pickupPoints: { id: string }[] = [],
): DraftErrors {
  const errors: DraftErrors = {}
  const name = clean(draft.name)
  if (name.length < 2 || name.length > 80) errors.name = true
  const phone = checkPhone(draft.phone, countryCode)
  if (phone.problem) errors.phone = phone.problem
  if (draft.method === "HOME") {
    if (!clean(draft.area)) errors.area = true
    const district = clean(draft.district)
    if (!district || district.length > 80) errors.district = true
  } else if (pickupPoints.length > 0 && !chosenPickupPoint(draft, pickupPoints)) {
    errors.pickupPoint = true
  }
  return errors
}

/** Sans espaces autour ni caractères de contrôle, comme côté serveur. */
// eslint-disable-next-line no-control-regex
export const clean = (value: string) => value.replace(/[\u0000-\u001f\u007f-\u009f]/g, "").trim()
