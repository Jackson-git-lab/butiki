import type { ShopCategory, ShopTemplate } from "./shop-api"

/** Couleurs proposées pour les boutons de la boutique, avec leur nom (clé de traduction). */
export const COLORS = [
  { value: "#3a2fa8", name: "indigo" },
  { value: "#0f766e", name: "teal" },
  { value: "#b45309", name: "amber" },
  { value: "#be123c", name: "garnet" },
  { value: "#1d1d1f", name: "black" },
  { value: "#7c3aed", name: "violet" },
] as const

/**
 * Réponses de l'assistant gardées sur l'appareil : si on ferme l'onglet ou si le réseau coupe, on reprend à la même
 * étape. Les fichiers choisis (logo, photo) n'y sont pas : ils seront envoyés au serveur de médias.
 */
export interface Draft {
  step: number
  countryCode: string
  phone: string
  name: string
  slug: string
  slugEdited: boolean
  category: ShopCategory | null
  template: ShopTemplate
  color: string
  productName: string
  productPrice: number | null
  cashOnDelivery: boolean
}

export const emptyDraft = (countryCode: string): Draft => ({
  step: 1,
  countryCode,
  phone: "",
  name: "",
  slug: "",
  slugEdited: false,
  category: null,
  template: "GENERAL",
  color: COLORS[0].value,
  productName: "",
  productPrice: null,
  cashOnDelivery: false,
})

const key = (accountId: string) => `butiki.assistant.${accountId}`

export function loadDraft(accountId: string): Partial<Draft> | null {
  try {
    const raw = localStorage.getItem(key(accountId))
    return raw ? (JSON.parse(raw) as Partial<Draft>) : null
  } catch {
    return null
  }
}

export function saveDraft(accountId: string, draft: Draft) {
  try {
    localStorage.setItem(key(accountId), JSON.stringify(draft))
  } catch {
    // Stockage plein ou interdit (navigation privée) : l'assistant marche quand même, sans reprise.
  }
}

export function clearDraft(accountId: string) {
  localStorage.removeItem(key(accountId))
}

/**
 * Premier produit et paiement à la livraison, saisis avant que le catalogue et les réglages de paiement existent :
 * le tableau de bord les reprendra pour cette boutique.
 */
export function savePendingSetup(
  shopId: string,
  setup: { productName: string; productPrice: number; cashOnDelivery: boolean },
) {
  try {
    localStorage.setItem(`butiki.boutique.${shopId}.a-configurer`, JSON.stringify(setup))
  } catch {
    // Voir saveDraft.
  }
}

/** Adresse proposée à partir du nom : minuscules, sans accents, tirets simples ; mêmes règles que l'API. */
export function slugify(name: string) {
  return name
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+/, "")
    .slice(0, 40)
    .replace(/-+$/, "")
}
