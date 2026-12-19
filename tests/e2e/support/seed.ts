import { request } from "@playwright/test"
import { Api } from "./api"
import { env } from "./env"
import { eventually } from "./wait"

export interface SeededShop {
  api: Api
  email: string
  shopId: string
  slug: string
  products: { id: string; name: string; priceAmount: number }[]
}

const PRODUCTS = [
  { name: "Pagne wax bleu", priceAmount: 5000 },
  { name: "Sac en raphia", priceAmount: 7500 },
  { name: "Sandales en cuir", priceAmount: 12000 },
  { name: "Boubou brodé", priceAmount: 25000 },
  { name: "Bracelet perlé", priceAmount: 2500 },
]

/** Un identifiant court, unique à chaque exécution : les scénarios ne se marchent pas dessus. */
const unique = () => `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`

/** Numéro mobile ivoirien (07 + 8 chiffres) unique : le faux Jèko garde un seul compte par numéro. */
const uniquePhone = () => {
  for (;;) {
    const digits = String(Math.floor(Math.random() * 1e8)).padStart(8, "0")
    // Les numéros qui finissent par 0409 sont réservés aux comptes déjà existants du faux Jèko.
    if (!digits.endsWith("0409")) return `+22507${digits}`
  }
}

/**
 * Prépare un commerçant de test : compte, boutique, informations légales, 5 produits en vente, publication.
 * Avec `onlinePayments`, il active aussi le paiement en ligne chez le faux Jèko (vérification d'identité validée).
 * `stockQuantity` fixe le stock de chaque produit (élevé pour le test de charge, qui réserve du stock en continu).
 */
export async function seedShop({ onlinePayments = false, stockQuantity = 20 } = {}): Promise<SeededShop> {
  const id = unique()
  const email = `marchand-${id}@example.org`
  const ownerPhone = uniquePhone()
  const payoutNumber = uniquePhone()
  const slug = `recette-${id}`
  const api = await Api.create()

  await api.signInWithEmail(email)
  const shop = await api.send<{ id: string }>("POST", "/shops", {
    name: `Boutique de recette ${id}`,
    slug,
    category: "FASHION_BEAUTY",
    template: "FASHION",
    country: "CI",
  })
  await api.refreshSession()

  await api.send("PUT", `/shops/${shop.id}/legal`, {
    sellerName: "Awa Kouassi",
    address: "Rue des Jardins, Cocody, Abidjan",
    email,
    phone: ownerPhone,
    taxesIncluded: true,
  })

  const products = []
  for (const product of PRODUCTS) {
    const created = await api.send<{ id: string }>("POST", `/shops/${shop.id}/products`, {
      ...product,
      description: `${product.name}, fait main.`,
      status: "ACTIVE",
      stockQuantity,
    })
    products.push({ id: created.id, ...product })
  }
  await activateSubscription(api, shop.id)
  await api.send("POST", `/shops/${shop.id}/publish`)

  if (onlinePayments) await activateOnlinePayments(api, shop.id, ownerPhone, payoutNumber)
  return { api, email, shopId: shop.id, slug, products }
}

interface Options {
  cities: { id: string; municipalities: { id: string }[] }[]
  categories: { id: string; activities: { id: string }[] }[]
}

/** Inscription chez le faux Jèko, puis validation de la vérification d'identité sur sa page. */
async function activateOnlinePayments(api: Api, shopId: string, ownerPhone: string, payoutNumber: string) {
  const path = `/shops/${shopId}/payment-account`
  const options = await api.get<Options>(`${path}/options`)
  const city = options.cities[0]
  const category = options.categories[0]
  if (!city?.municipalities[0] || !category?.activities[0]) throw new Error("Listes d'inscription vides")

  const account = await api.send<{ complianceUrl?: string }>("POST", path, {
    payoutNumber,
    owner: {
      phone: ownerPhone,
      firstName: "Awa",
      lastName: "Kouassi",
      sex: "F",
      birthDate: "1990-05-12",
      birthPlace: "Abidjan",
      nationality: "CIV",
      countryOfResidence: "CIV",
      city: "Abidjan",
      municipality: "Cocody",
      address: "Rue des Jardins",
    },
    business: {
      name: "Boutique de recette",
      category: category.id,
      categoryActivity: category.activities[0].id,
      address: "Rue des Jardins",
      city: city.id,
      municipality: city.municipalities[0].id,
      estimatedRevenueLow: 100_000,
      estimatedRevenueHigh: 500_000,
    },
  })
  if (!account.complianceUrl) throw new Error("Pas de page de vérification d'identité")

  // Le faux Jèko renvoie ensuite vers l'adresse de retour (HTTPS, hors de la pile) : on ne la suit pas.
  const sim = await request.newContext()
  const decision = await sim.post(`${env.jeko}${new URL(account.complianceUrl).pathname}/approve`, {
    maxRedirects: 0,
  })
  await sim.dispose()
  if (decision.status() >= 400) throw new Error(`Validation de l'identité : HTTP ${decision.status()}`)

  await eventually(
    async () => (await api.get<{ status: string }>(path)).status === "READY",
    "le compte de paiement prêt",
    { timeoutMs: 90_000 },
  )
}

/**
 * La publication exige un abonnement actif : on paie la première période comme le ferait le commerçant, sur la page
 * du faux Jèko (compte de Butiki simulé), puis on attend que l'abonnement soit publiable.
 */
async function activateSubscription(api: Api, shopId: string) {
  const subscription = await api.get<{ planCode: string; pricing?: { grossAmount: number } }>(
    `/shops/${shopId}/subscription`,
  )
  if (!subscription.pricing) throw new Error("Le paiement en ligne de l'abonnement n'est pas disponible")
  const charge = await api.send<{ paymentToken: string }>("POST", `/shops/${shopId}/subscription/checkout`, {
    planCode: subscription.planCode,
    expectedGrossAmount: subscription.pricing.grossAmount,
  })

  const paymentUrl = await eventually(async () => {
    const response = await fetch(`${env.api}/payments/public/${charge.paymentToken}`)
    if (!response.ok) return undefined
    return ((await response.json()) as { redirectUrl?: string }).redirectUrl
  }, "la page de paiement de l'abonnement")
  const paid = await fetch(`${env.jeko}${new URL(paymentUrl).pathname}/pay`, { method: "POST", redirect: "manual" })
  if (paid.status >= 400) throw new Error(`Paiement de l'abonnement : HTTP ${paid.status}`)

  await eventually(
    async () => (await api.get<{ publishable: boolean }>(`/shops/${shopId}/subscription`)).publishable,
    "l'abonnement actif",
    { timeoutMs: 90_000 },
  )
}
