import { COUNTRIES, formatPhone, getCountry, setCountryCode, type Country } from "../src/lib/countries"
/*
 * DONNÉES D'EXEMPLE : uniquement pour le prototype du design system.
 * Aucune n'est une vraie boutique, une vraie commande ou un vrai client.
 * Tous les chiffres affichés (compteurs, totaux) sont calculés à partir d'ici,
 * pour rester cohérents d'un écran à l'autre.
 */
import type { OrderStatus, PaymentStatus } from "../src/components/commerce"

export const SHIPPING = 1500

export interface OrderLine {
  productId: string
  name: string
  variant: string
  qty: number
  price: number
  image: string
}


export interface ProductImage {
  src: string
  /** Texte alternatif lu aux personnes aveugles ou malvoyantes. */
  alt: string
}

export interface ProductOption {
  name: string
  values: string[]
}

export interface ExampleProduct {
  id: string
  name: string
  price: number
  /** Prix avant réduction, affiché barré. */
  compareAt?: number
  stock: number
  status: "actif" | "brouillon"
  category: string
  images: ProductImage[]
  description: string
  /** Caractéristiques affichées en tableau sur la page produit. */
  details: Array<{ label: string; value: string }>
  options: ProductOption[]
  /** Ajouté il y a N jours : sert au tri « Nouveautés ». */
  addedDaysAgo: number
}

const img = (file: string, alt: string): ProductImage => ({ src: `/exemples/${file}.webp`, alt })

/** Couleur réelle de chaque coloris, pour les pastilles de la boutique. */
export const SWATCHES: Record<string, string> = {
  "Jaune et orange": "#e3a21a",
  "Bleu et rouge": "#2f4ea0",
  Multicolore: "#c2462e",
  Fleurie: "#3f8f8a",
}

export const products: ExampleProduct[] = [
  {
    id: "p1",
    addedDaysAgo: 40,
    name: "Sac cabas à fleurs",
    price: 15000,
    compareAt: 18000,
    stock: 12,
    status: "actif",
    category: "Mode",
    images: [
      img("sac-1", "Sac cabas en tissu imprimé rouge à fleurs, anses bleues, posé sur un banc"),
      img("sac-2", "Le sac vu de plus près, avec ses anses"),
      img("sac-3", "Gros plan sur le tissu à fleurs"),
    ],
    description:
      "Grand sac cabas en toile imprimée à fleurs, cousu à la main à Abidjan. Anses en sangle bleue, assez large pour un ordinateur portable de 14 pouces ou les courses de la semaine.",
    details: [
      { label: "Matière", value: "Toile imprimée, anses en sangle" },
      { label: "Dimensions", value: "40 × 35 × 12 cm" },
      { label: "Fabrication", value: "Cousu main à Abidjan" },
      { label: "Entretien", value: "Lavage à la main, à l’eau froide" },
    ],
    options: [],
  },
  {
    id: "p2",
    addedDaysAgo: 25,
    name: "Bracelet en perles",
    price: 2500,
    stock: 2,
    status: "actif",
    category: "Bijoux",
    images: [img("bracelet-1", "Manchette en perles de verre à motifs géométriques"), img("bracelet-2", "Bracelet de perles rouges, blanches et noires")],
    description: "Bracelet élastique en perles de verre, assemblé à la main. Taille unique, s’adapte à la plupart des poignets.",
    details: [
      { label: "Matière", value: "Perles de verre, fil élastique" },
      { label: "Taille", value: "Unique (16 à 19 cm)" },
    ],
    options: [],
  },
  {
    id: "p3",
    addedDaysAgo: 60,
    name: "Beurre de karité pur",
    price: 8000,
    stock: 1,
    status: "actif",
    category: "Beauté",
    images: [img("karite-1", "Pot ouvert de beurre de karité")],
    description: "Beurre de karité brut, non raffiné, pour la peau et les cheveux. Pot de 250 g.",
    details: [
      { label: "Contenance", value: "250 g" },
      { label: "Origine", value: "Nord de la Côte d’Ivoire" },
    ],
    options: [],
  },
  {
    id: "p4",
    addedDaysAgo: 12,
    name: "Robe évasée en pagne",
    price: 22000,
    stock: 6,
    status: "actif",
    category: "Mode",
    images: [
      img("robe-1", "Robe en pagne à rayures jaunes et orange, portée"),
      img("robe-2", "La robe dans un pagne bleu et rouge"),
      img("robe-3", "Détail du pagne à rayures"),
    ],
    description: "Robe évasée à manches courtes, en pagne wax. Longueur mi-mollet.",
    details: [
      { label: "Matière", value: "Wax 100 % coton" },
      { label: "Coupe", value: "Évasée, longueur mi-mollet" },
    ],
    options: [
      { name: "Taille", values: ["S", "M", "L", "XL"] },
      { name: "Coloris", values: ["Jaune et orange", "Bleu et rouge"] },
    ],
  },
  {
    id: "p5",
    addedDaysAgo: 3,
    name: "Foulard de tête en wax",
    price: 4500,
    stock: 0,
    status: "brouillon",
    category: "Mode",
    images: [img("foulard-1", "Foulard en wax bleu noué sur la tête")],
    description: "Foulard en wax à nouer sur la tête, ourlets cousus main.",
    details: [{ label: "Dimensions", value: "90 × 90 cm" }],
    options: [],
  },
  {
    id: "p6",
    addedDaysAgo: 2,
    name: "Pochette à fleurs",
    price: 7500,
    stock: 9,
    status: "actif",
    category: "Mode",
    images: [img("pochette-1", "Pochette zippée en tissu bleu à petites fleurs")],
    description: "Pochette doublée à fermeture éclair, cousue dans un tissu imprimé. Cordon amovible pour la porter à l’épaule.",
    details: [
      { label: "Matière", value: "Coton imprimé, doublure en coton" },
      { label: "Dimensions", value: "24 × 14 cm" },
    ],
    options: [],
  },
  {
    id: "p7",
    addedDaysAgo: 6,
    name: "Collier en perles",
    price: 4000,
    stock: 7,
    status: "actif",
    category: "Bijoux",
    images: [img("collier-1", "Colliers de perles de toutes les couleurs")],
    description: "Collier en perles de verre et de bois, fermoir doré. Assemblé à la main.",
    details: [
      { label: "Longueur", value: "45 cm" },
      { label: "Matière", value: "Perles de verre et de bois" },
    ],
    options: [],
  },
  {
    id: "p8",
    addedDaysAgo: 30,
    name: "Savon noir artisanal",
    price: 2000,
    stock: 24,
    status: "actif",
    category: "Beauté",
    images: [img("savon-1", "Boule de savon noir sur son papier d’emballage")],
    description: "Savon noir traditionnel à l’huile de palme et au beurre de karité, pour le corps et le visage.",
    details: [
      { label: "Poids", value: "200 g" },
      { label: "Peau", value: "Tous types de peau" },
    ],
    options: [],
  },
  {
    id: "p9",
    addedDaysAgo: 1,
    name: "Boucles d’oreilles en raphia",
    price: 3500,
    compareAt: 4500,
    stock: 3,
    status: "actif",
    category: "Bijoux",
    images: [img("boucles-1", "Paire de boucles d’oreilles fleurs en raphia")],
    description: "Boucles d’oreilles légères en raphia tressé, perles en bois. Crochets sans nickel.",
    details: [
      { label: "Diamètre", value: "5 cm" },
      { label: "Attache", value: "Crochet sans nickel" },
    ],
    options: [],
  },
  {
    id: "p10",
    addedDaysAgo: 4,
    name: "Chemise en pagne",
    price: 16000,
    stock: 10,
    status: "actif",
    category: "Mode",
    images: [img("chemise-1", "Chemise à manches courtes en pagne multicolore, portée"), img("chemise-2", "Chemise à fleurs, portée en duo")],
    description: "Chemise coupe droite à manches courtes, boutons nacrés. Coupée et cousue à Abidjan.",
    details: [
      { label: "Matière", value: "Wax 100 % coton" },
      { label: "Coupe", value: "Droite" },
    ],
    options: [
      { name: "Taille", values: ["M", "L", "XL", "XXL"] },
      { name: "Coloris", values: ["Multicolore", "Fleurie"] },
    ],
  },
  {
    id: "p11",
    addedDaysAgo: 18,
    name: "Huile de coco vierge",
    price: 5000,
    stock: 0,
    status: "actif",
    category: "Beauté",
    images: [img("coco-1", "Pot d’huile de coco entre deux noix ouvertes")],
    description: "Huile de coco pressée à froid, pour les cheveux, la peau et la cuisine. Flacon de 250 ml.",
    details: [{ label: "Contenance", value: "250 ml" }],
    options: [],
  },
  {
    id: "p12",
    addedDaysAgo: 5,
    name: "Panier tressé",
    price: 9000,
    stock: 8,
    status: "actif",
    category: "Maison",
    images: [img("panier-1", "Paniers tressés à anses gainées de cuir")],
    description: "Panier tressé à la main en fibres de rônier, solide et léger. Pour le marché, le linge ou comme rangement.",
    details: [
      { label: "Matière", value: "Fibres de rônier" },
      { label: "Dimensions", value: "40 × 30 cm" },
    ],
    options: [],
  },
  {
    id: "p13",
    addedDaysAgo: 9,
    name: "Coussin en bogolan",
    price: 12000,
    compareAt: 14000,
    stock: 6,
    status: "actif",
    category: "Maison",
    images: [img("coussin-1", "Coussins en bogolan noir et blanc sur un canapé")],
    description: "Housse en bogolan teinte à la boue, motifs peints à la main. Garnissage inclus.",
    details: [
      { label: "Dimensions", value: "45 × 45 cm" },
      { label: "Entretien", value: "Housse lavable à la main" },
    ],
    options: [],
  },
  {
    id: "p14",
    addedDaysAgo: 2,
    name: "Bougie parfumée vétiver",
    price: 7000,
    stock: 15,
    status: "actif",
    category: "Maison",
    images: [img("bougie-1", "Bougie allumée dans un verre")],
    description: "Cire végétale et racines de vétiver. Environ 40 heures de combustion.",
    details: [
      { label: "Poids", value: "200 g" },
      { label: "Combustion", value: `Environ 40$ h` },
    ],
    options: [],
  },
  {
    id: "p15",
    addedDaysAgo: 3,
    name: "Bissap séché",
    price: 2500,
    stock: 30,
    status: "actif",
    category: "Épicerie",
    images: [img("bissap-1", "Fleurs de bissap séchées sortant d’un sachet kraft")],
    description: "Fleurs d’hibiscus séchées au soleil, pour le jus de bissap ou l’infusion.",
    details: [
      { label: "Poids", value: "250 g" },
      { label: "Conservation", value: "À l’abri de l’humidité" },
    ],
    options: [],
  },
  {
    id: "p16",
    addedDaysAgo: 14,
    name: "Miel de karité",
    price: 6000,
    stock: 2,
    status: "actif",
    category: "Épicerie",
    images: [img("miel-1", "Pot de miel ambré")],
    description: "Miel récolté dans les parcs à karité, non chauffé, non filtré.",
    details: [{ label: "Contenance", value: "500 g" }],
    options: [],
  },
  {
    id: "p17",
    addedDaysAgo: 1,
    name: "Café Touba",
    price: 3000,
    stock: 22,
    status: "actif",
    category: "Épicerie",
    images: [img("cafe-1", "Sac de toile rempli de grains de café")],
    description: "Café torréfié au djar (poivre de Guinée) et clou de girofle, moulu.",
    details: [{ label: "Poids", value: "250 g" }],
    options: [],
  },
]
/** Seuil d'alerte de stock (exemple). */
export const LOW_STOCK = 3
export const lowStock = products.filter((p) => p.status === "actif" && p.stock > 0 && p.stock <= LOW_STOCK).length

/* ------------------------------ Essai et offres ------------------------------ */
/** Durée de l'essai : paramètre de la plateforme, 14 jours par défaut (à confirmer). */
export const TRIAL_DAYS = 14
/** Jours restants dans l'exemple. */
export const TRIAL_DAYS_LEFT = 12

export interface Plan {
  id: "essentiel" | "pro" | "business"
  name: string
  price: number
  /** Prix encore indicatif dans le cahier des charges (A.6). */
  indicative?: boolean
  summary: string
  features: string[]
}

/** Offres et contenus repris du cahier des charges (A.6). */
export const PLANS: Plan[] = [
  {
    id: "essentiel",
    name: "Essentiel",
    price: 5000,
    summary: "Pour démarrer et vendre en ligne.",
    features: ["1 boutique, jusqu’à 200 produits", "Adresse de boutique Butiki incluse", "Wave, carte Visa et paiement à la livraison", "Codes promo", "Statistiques de base"],
  },
  {
    id: "pro",
    name: "Pro",
    price: 15000,
    indicative: true,
    summary: "Pour grandir avec une équipe.",
    features: ["Produits illimités", "Votre propre nom de domaine", "3 employés", "Import de produits par fichier", "Notifications WhatsApp", "Statistiques détaillées"],
  },
  {
    id: "business",
    name: "Business",
    price: 40000,
    summary: "Pour plusieurs points de vente.",
    features: ["Tout le contenu de Pro", "10 employés", "Plusieurs points de retrait", "Assistance prioritaire", "Export comptable"],
  },
]

/* ------------------------------ Boutique d'exemple ------------------------------ */

/** Réglages de la boutique d'exemple, faits par le commerçant dans « Boutique » et « Livraison ». */
export const shopExample = {
  /** Livraison offerte à partir de ce montant d'articles (réglage de Livraison). */
  freeShippingFrom: 30000,
  phone: "0700000000",
  address: "Cocody, Riviera 2, Abidjan",
  hours: `Du lundi au samedi, de 9 h à 19 h`,
  tagline: "Sacs, bijoux et soins faits main à Abidjan.",
  city: "Abidjan",
  socials: [
    { label: "Facebook", href: "https://www.facebook.com/" },
    { label: "Instagram", href: "https://www.instagram.com/" },
    { label: "TikTok", href: "https://www.tiktok.com/" },
  ],
}

/* --------------------------------- Livraison --------------------------------- */

export interface DeliveryZone {
  id: string
  name: string
  /** Communes ou quartiers couverts. */
  areas: string[]
  fee: number
  delay: string
}

/** Zones et frais par commune (réglage « Livraison » du commerçant, exemple), selon le pays. */
const zonesFor = (c: Country): DeliveryZone[] =>
  c.areas.map((z, i) => ({ id: `z${i + 1}`, name: z.name, areas: z.areas, fee: [SHIPPING, 2000, 2500][i] ?? 2500, delay: [`24 h`, `24 à 48 h`, `48 h`][i] ?? `48 h` }))
export let zonesExample: DeliveryZone[] = zonesFor(getCountry())

export const zoneOf = (city: string, zones: DeliveryZone[] = zonesExample) => zones.find((z) => z.areas.includes(city))

/** Frais de livraison à domicile : selon la commune, offerts au-delà d'un montant d'articles. */
export const shippingFor = (subtotal: number, city?: string, zones: DeliveryZone[] = zonesExample, freeFrom = shopExample.freeShippingFrom) =>
  subtotal >= freeFrom ? 0 : (city ? zoneOf(city, zones)?.fee : undefined) ?? SHIPPING

/* ------------------------------ Commandes d'exemple ------------------------------ */

export interface ExampleOrder {
  id: string
  date: string
  today: boolean
  time: string
  customer: string
  phone: string
  /** Lignes reprises du catalogue : prix et photos identiques à la fiche produit. */
  lines: OrderLine[]
  subtotal: number
  /** Frais de livraison selon la règle de la boutique (offerte dès 30 000 FCFA). */
  shipping: number
  total: number
  payment: PaymentStatus
  method: "Wave" | "Carte Visa" | "À la livraison"
  status: OrderStatus
  city: string
  /** Signal partagé entre boutiques Butiki : livraisons refusées par ce numéro ailleurs (exemple). */
  refusedElsewhere?: number
}

type Draft = Omit<ExampleOrder, "lines" | "subtotal" | "shipping" | "total" | "city" | "phone"> & {
  items: Array<[productId: string, qty: number, variant?: string]>
  /** Commune : [zone, commune] dans les zones du pays. */
  at: [number, number]
  /** Numéro du client d’exemple. */
  client: number
}

/** Numéro d’exemple du client n, au format du pays : « 07 00 00 01 01 », « 77 000 01 01 »… */
const clientPhone = (n: number, c: Country) => formatPhone((c.mobilePrefix + "0".repeat(12)).slice(0, c.digits - 4) + String(n).padStart(2, "0").repeat(2), c)

function build(d: Draft, c: Country): ExampleOrder {
  const { items, at, client, ...draft } = d
  const zone = c.areas[Math.min(at[0], c.areas.length - 1)]!
  const rest = { ...draft, city: zone.areas[Math.min(at[1], zone.areas.length - 1)]!, phone: clientPhone(client, c) }
  const lines = items.map(([id, qty, variant]) => {
    const p = products.find((x) => x.id === id)!
    return { productId: id, name: p.name, variant: variant ?? "", qty, price: p.price, image: p.images[0]!.src }
  })
  const subtotal = lines.reduce((s, l) => s + l.price * l.qty, 0)
  const shipping = shippingFor(subtotal, rest.city, zonesFor(c))
  return { ...rest, lines, subtotal, shipping, total: subtotal + shipping }
}

const DRAFTS: Draft[] = [
  { id: "1048", date: "Aujourd’hui, 14:32", today: true, time: "14:32", customer: "Client exemple 1", client: 1, payment: "reussi", method: "Wave", status: "payee", at: [0, 0],
    items: [["p4", 1, "Taille M, Jaune et orange"], ["p2", 1]] },
  { id: "1047", date: "Aujourd’hui, 11:05", today: true, time: "11:05", customer: "Client exemple 2", client: 2, payment: "a_la_livraison", method: "À la livraison", status: "nouvelle", at: [1, 0], refusedElsewhere: 2,
    items: [["p6", 1]] },
  { id: "1046", date: "Aujourd’hui, 09:47", today: true, time: "09:47", customer: "Client exemple 3", client: 3, payment: "en_attente", method: "Wave", status: "nouvelle", at: [0, 2],
    items: [["p4", 1, "Taille L, Bleu et rouge"], ["p1", 1]] },
  { id: "1045", date: "Hier, 18:20", today: false, time: "18:20", customer: "Client exemple 4", client: 4, payment: "reussi", method: "Carte Visa", status: "en_preparation", at: [0, 1],
    items: [["p1", 1]] },
  { id: "1044", date: "Hier, 16:02", today: false, time: "16:02", customer: "Client exemple 5", client: 5, payment: "reussi", method: "Wave", status: "expediee", at: [2, 0],
    items: [["p10", 1, "Taille L, Multicolore"], ["p7", 1], ["p2", 2]] },
  { id: "1043", date: "Hier, 10:14", today: false, time: "10:14", customer: "Client exemple 6", client: 6, payment: "echoue", method: "Wave", status: "annulee", at: [1, 1],
    items: [["p9", 1], ["p8", 1]] },
  { id: "1042", date: "29 nov., 15:40", today: false, time: "15:40", customer: "Client exemple 7", client: 7, payment: "reussi", method: "Wave", status: "livree", at: [0, 3],
    items: [["p3", 1], ["p8", 2]] },
  { id: "1041", date: "28 nov., 12:09", today: false, time: "12:09", customer: "Client exemple 1", client: 1, payment: "rembourse", method: "Carte Visa", status: "remboursee", at: [0, 0],
    items: [["p4", 2, "Taille S, Jaune et orange"], ["p6", 1]] },
] satisfies Draft[]

export let orders: ExampleOrder[] = DRAFTS.map((d) => build(d, getCountry()))

export const linesOf = (o: ExampleOrder) => o.lines

/* ------------------------------- Analyse du risque ------------------------------- */

export type RiskLevel = "faible" | "moyen" | "eleve"
export interface OrderRisk {
  level: RiskLevel
  /** Raisons, dans l'ordre d'importance ; « bad » = augmente le risque. */
  reasons: Array<{ text: string; bad: boolean }>
  advice: string
}

/**
 * Risque d'une commande, comme l'analyse des fraudes de Shopify, adapté à l'Afrique de l'Ouest :
 * le risque principal est la fausse commande payée à la livraison (le commerçant paie le livreur pour rien).
 * Calculé uniquement à partir des données de la commande et des signaux partagés entre boutiques.
 */
export function orderRisk(o: ExampleOrder, all: ExampleOrder[] = orders): OrderRisk {
  const reasons: OrderRisk["reasons"] = []
  let score = 0
  const history = all.filter((x) => x.phone === o.phone && x.id !== o.id)
  const cod = o.method === "À la livraison"
  if (o.payment === "reussi" || o.payment === "rembourse") reasons.push({ text: `Paiement confirmé par ${o.method === "Wave" ? "Wave" : "la banque"}`, bad: false })
  if (cod && !history.length) { score += 1; reasons.push({ text: "Premier achat de ce client, payé à la livraison", bad: true }) }
  if (cod && o.total >= 30000) { score += 1; reasons.push({ text: "Montant élevé payé à la livraison", bad: true }) }
  if (o.refusedElsewhere) { score += 2; reasons.push({ text: `Ce numéro a refusé ${o.refusedElsewhere} livraisons dans d’autres boutiques Butiki`, bad: true }) }
  if (history.some((x) => x.payment === "echoue")) { score += 1; reasons.push({ text: "Paiement refusé récemment avec ce numéro", bad: true }) }
  if (history.some((x) => x.status === "livree" || x.payment === "reussi")) { score -= 1; reasons.push({ text: `${history.length} commande${history.length > 1 ? "s" : ""} déjà réussie${history.length > 1 ? "s" : ""} avec ce numéro`, bad: false }) }
  if (o.payment === "en_attente") reasons.push({ text: "Paiement Wave en attente\u00a0: n’expédiez pas avant la confirmation", bad: true })
  const level: RiskLevel = score >= 2 ? "eleve" : score === 1 ? "moyen" : "faible"
  const advice =
    level === "eleve" ? "Appelez le client pour confirmer avant de préparer. Vous pouvez demander un paiement par Wave avant l’envoi."
    : level === "moyen" ? "Un appel de confirmation avant l’expédition évite un aller-retour du livreur."
    : "Rien d’inhabituel. Vous pouvez préparer la commande."
  return { level, reasons, advice }
}
export const itemCount = (o: ExampleOrder) => o.lines.reduce((n, l) => n + l.qty, 0)

/** Commandes à traiter : nouvelles, payées à préparer, en préparation. */
export const isToHandle = (o: ExampleOrder) => o.status === "nouvelle" || o.status === "payee" || o.status === "en_preparation"
/** Commandes à préparer : payées ou à payer à la livraison, pas encore expédiées. */
export const isToPrepare = (o: ExampleOrder) =>
  (o.status === "payee" || o.status === "en_preparation") || (o.status === "nouvelle" && o.payment === "a_la_livraison")

const statsOf = (orders: ExampleOrder[]) => ({
  toHandle: orders.filter(isToHandle).length,
  toPrepare: orders.filter(isToPrepare).length,
  failedPayments: orders.filter((o) => o.payment === "echoue").length,
  todayOrders: orders.filter((o) => o.today).length,
  /** Ventes du jour : uniquement l'argent réellement encaissé. */
  todaySales: orders.filter((o) => o.today && o.payment === "reussi").reduce((s, o) => s + o.total, 0),
})
export let stats = statsOf(orders)

/* ------------------------------- Clients d'exemple ------------------------------- */

export interface ExampleCustomer {
  phone: string
  name: string
  city: string
  orders: ExampleOrder[]
  /** Montant réellement encaissé (paiements réussis). */
  spent: number
  lastDate: string
}

/** Clients déduits des commandes : un client = un numéro de téléphone. */
const customersOf = (orders: ExampleOrder[]): ExampleCustomer[] => Object.values(
  orders.reduce<Record<string, ExampleOrder[]>>((acc, o) => ((acc[o.phone] ??= []).push(o), acc), {}),
).map((os) => ({
  phone: os[0]!.phone,
  name: os[0]!.customer,
  city: os[0]!.city,
  orders: os,
  spent: os.filter((o) => o.payment === "reussi").reduce((s, o) => s + o.total, 0),
  lastDate: os[0]!.date,
}))
export let customers = customersOf(orders)

/* ------------------------------- Codes promo d'exemple ------------------------------- */

export interface PromoCode {
  code: string
  kind: "pourcentage" | "montant" | "livraison"
  value: number
  /** Montant minimum d'articles, en FCFA. */
  minimum: number
  uses: number
  limit: number | null
  ends: string | null
  active: boolean
}

export const promosExample: PromoCode[] = [
  { code: "BIENVENUE10", kind: "pourcentage", value: 10, minimum: 0, uses: 4, limit: null, ends: null, active: true },
  { code: "TABASKI", kind: "montant", value: 2000, minimum: 15000, uses: 0, limit: 50, ends: "31 déc. 2026", active: true },
  { code: "LIVRAISONOFFERTE", kind: "livraison", value: 0, minimum: 10000, uses: 11, limit: null, ends: "30 nov. 2026", active: false },
]

/** Remise d'un code sur un panier. null si le code ne s'applique pas. */
export function promoDiscount(p: PromoCode, subtotal: number, shipping: number): { amount: number; label: string } | null {
  if (!p.active || subtotal < p.minimum) return null
  if (p.kind === "pourcentage") return { amount: Math.round((subtotal * p.value) / 100), label: `−${p.value} %` }
  if (p.kind === "montant") return { amount: Math.min(p.value, subtotal), label: "Remise" }
  return { amount: shipping, label: "Livraison offerte" }
}

/* --------------------------------- Équipe --------------------------------- */

export interface TeamMember {
  name: string
  phone: string
  role: "Propriétaire" | "Employé"
  status: "actif" | "invité"
}

export let teamExample: TeamMember[] = [{ name: "Commerçant exemple", phone: formatPhone(shopExample.phone), role: "Propriétaire", status: "actif" }]

/* ------------------------------- Visites d'exemple ------------------------------- */

/** Visites des 7 derniers jours (exemple : dans le vrai produit, mesurées par la vitrine). */
export const visitsWeek = [96, 120, 88, 140, 165, 150, 182]

/* ------------------------------- Pays de la boutique ------------------------------- */

/**
 * Change le pays de la boutique d’exemple : indicatif, format des numéros, devise,
 * villes et zones de livraison. Les modules qui importent ces données voient les nouvelles valeurs.
 */
export function applyCountry(code: string) {
  setCountryCode(code)
  const c = getCountry()
  zonesExample = zonesFor(c)
  orders = DRAFTS.map((d) => build(d, c))
  stats = statsOf(orders)
  customers = customersOf(orders)
  shopExample.phone = (c.mobilePrefix + "0".repeat(12)).slice(0, c.digits)
  shopExample.city = c.city
  shopExample.address = `${c.areas[0]!.areas[0]}, ${c.city}`
  shopExample.tagline = `Sacs, bijoux et soins faits main à ${c.city}.`
  teamExample = [{ name: "Commerçant exemple", phone: formatPhone(shopExample.phone), role: "Propriétaire", status: "actif" }]
}

export { COUNTRIES }

/* ------------------------------ Publicités de la boutique ------------------------------ */

export type TemplateId = "mode" | "alimentation" | "general"

/** Une bannière du carrousel d'accueil, créée par le commerçant (ses propres promotions). */
export interface AdSlide {
  id: string
  /** Chemin de l'image ; « @1 », « @2 », « @3 » = visuel d'exemple du modèle. */
  image: string
  title: string
  text: string
  cta: string
  href: string
  /** Texte clair sur image sombre, ou l'inverse. */
  tone: "sombre" | "clair"
  active: boolean
  /** Fin de la diffusion (facultatif), date au format AAAA-MM-JJ. */
  until: string | null
  /** Conditions d'une promotion, affichées avec la bannière (loi n° 2013-546, art. 11). */
  terms?: string
}

/** Emplacement publicitaire au milieu de l'accueil. */
export interface AdTile {
  id: string
  image: string
  title: string
  text: string
  href: string
  tone: "sombre" | "clair"
  active: boolean
}

const IMG_KEY: Record<TemplateId, string> = { mode: "elegance", alimentation: "marche", general: "galerie" }
export const adImage = (image: string, template: TemplateId) =>
  image.startsWith("@") ? `/exemples/hero-${IMG_KEY[template]}-${image.slice(1)}.webp` : image

export const DEMO_SLIDES: Record<TemplateId, AdSlide[]> = {
  mode: [
    { id: "s1", image: "@1", title: "Collection Harmattan", text: "Des pagnes choisis un à un, cousus à la main en petites séries.", cta: "Découvrir", href: "#/boutique/collection/Mode", tone: "sombre", active: true, until: null },
    { id: "s2", image: "@2", title: "Les robes de la saison", text: "Coupes longues, wax 100 % coton, du S au XL.", cta: "Voir les robes", href: "#/boutique/produit/p4", tone: "sombre", active: true, until: null },
    { id: "s3", image: "@3", title: "−10 % sur votre première commande", text: "Avec le code BIENVENUE10, sur tous les bijoux et accessoires.", cta: "Voir les bijoux", href: "#/boutique/collection/Bijoux", tone: "sombre", active: true, until: "2026-12-31", terms: "Sur la première commande, sans minimum d’achat. Un seul code par commande." },
  ],
  alimentation: [
    { id: "s1", image: "@1", title: "Le marché, livré chez vous", text: "Karité, miel, bissap\u00a0: des produits choisis chez les producteurs.", cta: "Faire mes courses", href: "#/boutique/collection/Épicerie", tone: "sombre", active: true, until: null },
    { id: "s2", image: "@2", title: "Café Touba fraîchement moulu", text: "Torréfié au djar, livré en 24 h.", cta: "Commander", href: "#/boutique/produit/p17", tone: "sombre", active: true, until: null },
    { id: "s3", image: "@3", title: "−10 % sur la première commande", text: "Avec le code BIENVENUE10.", cta: "J’en profite", href: "#/boutique/collection", tone: "sombre", active: true, until: "2026-12-31", terms: "Sur la première commande, sans minimum d’achat. Un seul code par commande." },
  ],
  general: [
    { id: "s1", image: "@1", title: "Fait main, pour la maison", text: "Paniers, bougies et coussins de nos ateliers.", cta: "Découvrir", href: "#/boutique/collection/Maison", tone: "sombre", active: true, until: null },
    { id: "s2", image: "@2", title: "Le bogolan revient", text: "Coussins teints à la boue, motifs peints à la main.", cta: "Voir les coussins", href: "#/boutique/produit/p13", tone: "sombre", active: true, until: null },
    { id: "s3", image: "@3", title: "−10 % sur la première commande", text: "Avec le code BIENVENUE10, sur toute la boutique.", cta: "Voir la boutique", href: "#/boutique/collection", tone: "sombre", active: true, until: "2026-12-31", terms: "Sur la première commande, sans minimum d’achat. Un seul code par commande." },
  ],
}

export const DEMO_TILES: AdTile[] = [
  { id: "t1", image: "/exemples/promo-mode.webp", title: "La mode en wax", text: "Robes, chemises et pochettes", href: "#/boutique/collection/Mode", tone: "sombre", active: true },
  { id: "t2", image: "/exemples/promo-bijoux.webp", title: "Bijoux en perles", text: "Dès 3 500 FCFA", href: "#/boutique/collection/Bijoux", tone: "sombre", active: true },
  { id: "t3", image: "/exemples/promo-maison.webp", title: "Maison", text: "Bogolan, paniers, bougies", href: "#/boutique/collection/Maison", tone: "sombre", active: true },
  { id: "t4", image: "/exemples/promo-epicerie.webp", title: "Épicerie", text: "Bissap, miel, café Touba", href: "#/boutique/collection/Épicerie", tone: "sombre", active: true },
]

/** Messages du bandeau défilant, écrits par le commerçant. */
export const DEMO_TICKER = ["Nouveautés chaque vendredi", "Code BIENVENUE10 : −10 % sur la première commande", "Échange sous 7 jours"]
