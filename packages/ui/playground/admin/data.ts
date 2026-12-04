/*
 * DONNÉES D'EXEMPLE de l'administration de la plateforme (équipe Butiki).
 * Aucune boutique, aucun commerçant, aucune transaction réelle.
 */
import { useSyncExternalStore } from "react"

import { orders } from "../data"

export type ShopStatus = "essai" | "active" | "pause" | "suspendue" | "a_valider"

export interface AdminShop {
  id: string
  name: string
  owner: string
  phone: string
  city: string
  category: string
  plan: "Essentiel" | "Pro" | "Business" | null
  status: ShopStatus
  created: string
  products: number
  /** Commandes et volume d'affaires des 30 derniers jours (payés sur les comptes des commerçants). */
  orders30: number
  volume30: number
  wave: boolean
  card: boolean
  suspendReason?: string
  /** Vérification d'identité du commerçant (b1 suit l'état du prototype). */
  kyc: "aucune" | "examen" | "verifiee" | "refusee"
  /** Signaux de risque détectés automatiquement (exemples). */
  risks: string[]
}

const paidVolume = orders.filter((o) => o.payment === "reussi").reduce((s, o) => s + o.total, 0)

export const adminShops: AdminShop[] = [
  { id: "b1", name: "Boutique exemple", owner: "Commerçant exemple", phone: "07 00 00 00 00", city: "Cocody", category: "Mode", plan: null, status: "essai", created: "20 nov. 2026", products: 11, orders30: orders.length, volume30: paidVolume, wave: false, card: false, kyc: "aucune", risks: [] },
  { id: "b2", name: "Boutique exemple 2", owner: "Commerçant exemple 2", phone: "05 00 00 00 02", city: "Plateau", category: "Beauté", plan: "Pro", status: "active", created: "3 sept. 2026", products: 64, orders30: 112, volume30: 1_486_000, wave: true, card: true, kyc: "verifiee", risks: [] },
  { id: "b3", name: "Boutique exemple 3", owner: "Commerçant exemple 3", phone: "01 00 00 00 03", city: "Yopougon", category: "Alimentation", plan: "Essentiel", status: "active", created: "17 oct. 2026", products: 38, orders30: 57, volume30: 412_500, wave: true, card: false, kyc: "verifiee", risks: [] },
  { id: "b4", name: "Boutique exemple 4", owner: "Commerçant exemple 4", phone: "07 00 00 00 04", city: "Bouaké", category: "Artisanat", plan: "Business", status: "active", created: "12 juil. 2026", products: 210, orders30: 248, volume30: 3_920_000, wave: true, card: true, kyc: "verifiee", risks: [] },
  { id: "b5", name: "Boutique exemple 5", owner: "Commerçant exemple 5", phone: "05 00 00 00 05", city: "Marcory", category: "Mode", plan: null, status: "pause", created: "2 oct. 2026", products: 7, orders30: 0, volume30: 0, wave: false, card: false, kyc: "aucune", risks: [] },
  { id: "b6", name: "Boutique exemple 6", owner: "Commerçant exemple 6", phone: "01 00 00 00 06", city: "Abobo", category: "Beauté", plan: "Essentiel", status: "suspendue", created: "25 août 2026", products: 19, orders30: 4, volume30: 36_000, wave: true, card: false, suspendReason: "Vente répétée de produits interdits malgré deux avertissements.", kyc: "verifiee", risks: ["3 produits retirés pour vente interdite"] },
  { id: "b7", name: "Boutique exemple 7", owner: "Commerçant exemple 7", phone: "07 00 00 00 07", city: "San-Pédro", category: "Alimentation", plan: null, status: "a_valider", created: "1 déc. 2026", products: 3, orders30: 0, volume30: 0, wave: false, card: false, kyc: "examen",
    risks: ["Même appareil que Boutique exemple 6, suspendue", "Prix 70\u00a0% sous la moyenne de la catégorie", "Photos identiques à celles d’une autre boutique", "Adresse e-mail créée il y a moins de 24 heures"] },
]

export const STATUS_LABEL: Record<ShopStatus, string> = {
  essai: "En essai",
  active: "Active",
  pause: "En pause",
  suspendue: "Suspendue",
  a_valider: "À valider",
}

export interface Report {
  id: string
  shopId: string
  product: string
  reason: string
  by: string
  date: string
  status: "ouvert" | "retire" | "rejete"
}

export const reports: Report[] = [
  { id: "r1", shopId: "b6", product: "Crème éclaircissante (exemple)", reason: "Cosmétique non autorisé à la vente", by: "Signalement d’un client", date: "Aujourd’hui, 10:12", status: "ouvert" },
  { id: "r2", shopId: "b3", product: "Comprimés minceur (exemple)", reason: "Médicament vendu sans autorisation", by: "Détection automatique (mots interdits)", date: "Hier, 17:40", status: "ouvert" },
  { id: "r3", shopId: "b2", product: "Sac imitation de marque (exemple)", reason: "Contrefaçon présumée", by: "Signalement d’un client", date: "29 nov., 09:05", status: "rejete" },
]

/** Signalements de boutiques entières, envoyés par les clients depuis « Signaler cette boutique ». */
export interface ShopReport {
  id: string
  shopId: string
  reason: string
  detail: string
  date: string
  count: number
  status: "ouvert" | "classe" | "suspendue"
}
export const shopReports: ShopReport[] = [
  { id: "sr1", shopId: "b7", reason: "J’ai payé mais je n’ai rien reçu", detail: "Paiement Wave fait il y a 6 jours, le vendeur ne répond plus (exemple).", date: "Aujourd’hui, 09:31", count: 3, status: "ouvert" },
  { id: "sr2", shopId: "b2", reason: "Le produit reçu est très différent", detail: "Couleur différente de la photo (exemple).", date: "27 nov., 14:02", count: 1, status: "classe" },
]

/** Catégories interdites sur la plateforme (à valider avec un juriste). */
export const bannedCategories = [
  "Médicaments et produits de santé sans autorisation",
  "Cosmétiques dépigmentants non autorisés",
  "Armes, munitions et explosifs",
  "Contrefaçons",
  "Produits du tabac et cigarettes électroniques",
  "Animaux vivants protégés",
]

export interface Reconciliation {
  ref: string
  shopId: string
  order: string
  provider: "Wave" | "Carte"
  amount: number
  butiki: string
  partner: string
  ok: boolean
  date: string
}

/** Rapprochement : statut connu de Butiki comparé au relevé du prestataire (aucun fonds détenu). */
export const reconciliations: Reconciliation[] = [
  { ref: "EXEMPLE-W-8841", shopId: "b2", order: "2231", provider: "Wave", amount: 18_500, butiki: "Payé", partner: "Réussi", ok: true, date: "Aujourd’hui, 14:02" },
  { ref: "EXEMPLE-W-8839", shopId: "b4", order: "5120", provider: "Wave", amount: 42_000, butiki: "En attente", partner: "Réussi", ok: false, date: "Aujourd’hui, 13:47" },
  { ref: "EXEMPLE-C-1204", shopId: "b2", order: "2229", provider: "Carte", amount: 27_000, butiki: "Payé", partner: "Réussi", ok: true, date: "Aujourd’hui, 12:31" },
  { ref: "EXEMPLE-W-8830", shopId: "b3", order: "0912", provider: "Wave", amount: 9_500, butiki: "Échoué", partner: "Échoué", ok: true, date: "Aujourd’hui, 11:15" },
  { ref: "EXEMPLE-C-1199", shopId: "b4", order: "5113", provider: "Carte", amount: 64_000, butiki: "Payé", partner: "Remboursé", ok: false, date: "Hier, 19:58" },
]

export interface InternalUser {
  name: string
  email: string
  role: "ADMIN" | "SUPPORT"
  last: string
}

export const internalUsers: InternalUser[] = [
  { name: "Administrateur exemple", email: "admin@exemple.butiki.ci", role: "ADMIN", last: "Aujourd’hui, 15:10" },
  { name: "Support exemple 1", email: "support1@exemple.butiki.ci", role: "SUPPORT", last: "Aujourd’hui, 14:55" },
  { name: "Support exemple 2", email: "support2@exemple.butiki.ci", role: "SUPPORT", last: "Hier, 18:03" },
]

export interface LogEntry {
  who: string
  what: string
  target: string
  reason?: string
  when: string
}

export const auditLog: LogEntry[] = [
  { who: "Administrateur exemple", what: "a suspendu la boutique", target: "Boutique exemple 6", reason: "Vente répétée de produits interdits malgré deux avertissements.", when: "28 nov., 16:20" },
  { who: "Support exemple 1", what: "a consulté la commande n°\u00a05120", target: "Boutique exemple 4", when: "Aujourd’hui, 14:12" },
  { who: "Administrateur exemple", what: "a rejeté le signalement", target: "Sac imitation de marque (exemple)", reason: "Article artisanal sans logo, pas de contrefaçon.", when: "29 nov., 11:30" },
  { who: "Administrateur exemple", what: "a modifié la durée d’essai", target: "Paramètres de la plateforme", reason: "Aligner sur la décision du 2 décembre.", when: "2 déc., 09:00" },
]

/* ------------------------------ État de la démonstration ------------------------------ */

interface AdminState {
  shops: AdminShop[]
  reports: Report[]
  log: LogEntry[]
  recon: Reconciliation[]
  prices: Record<string, number>
  trialDays: number
  users: InternalUser[]
  shopReports: ShopReport[]
}
let state: AdminState = {
  shopReports,
  shops: adminShops,
  reports,
  log: auditLog,
  recon: reconciliations,
  prices: { Essentiel: 5000, Pro: 15000, Business: 40000 },
  trialDays: 14,
  users: internalUsers,
}
const subs = new Set<() => void>()
export function setAdmin(patch: Partial<AdminState>) {
  state = { ...state, ...patch }
  subs.forEach((f) => f())
}
export function useAdmin() {
  return useSyncExternalStore(
    (f) => {
      subs.add(f)
      return () => subs.delete(f)
    },
    () => state,
  )
}
/** Ajoute une ligne au journal : toute action de l'équipe y est tracée. */
export function logAction(what: string, target: string, reason?: string) {
  setAdmin({ log: [{ who: "Administrateur exemple", what, target, reason, when: "À l’instant" }, ...state.log] })
}
