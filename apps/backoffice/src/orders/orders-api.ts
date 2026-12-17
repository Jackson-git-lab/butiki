import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type OrderSummary = components["schemas"]["OrderSummary"]
export type OrderDetail = components["schemas"]["OrderDetail"]
export type OrderStatus = OrderSummary["status"]
export type OrderPage = components["schemas"]["OrderPage"]

export const PAGE_SIZE = 20

/** Onglets de la liste : chacun regroupe des statuts (l'API ne filtre que sur un statut à la fois). */
export const TABS = ["ALL", "TO_HANDLE", "PAID", "SHIPPED", "DONE"] as const
export type Tab = (typeof TABS)[number]

const TAB_STATUSES: Record<Tab, (OrderStatus | undefined)[]> = {
  ALL: [undefined],
  TO_HANDLE: ["PENDING_PAYMENT", "PAID", "PREPARING"],
  PAID: ["PAID"],
  SHIPPED: ["SHIPPED"],
  DONE: ["DELIVERED", "CANCELLED", "REFUNDED"],
}

function fetchPage(shopId: string, status: OrderStatus | undefined, page: number) {
  return call(() =>
    withRefresh(() =>
      api.commerce.GET("/shops/{shopId}/orders", {
        params: { path: { shopId }, query: { status, page, size: PAGE_SIZE } },
      }),
    ),
  )
}

/**
 * Une page de commandes pour un onglet. Quand l'onglet couvre plusieurs statuts, on lit la même page de
 * chaque statut et on fusionne par date décroissante. Une commande en attente de paiement n'est « à traiter »
 * que si elle se règle à la livraison : en ligne, c'est le client qui doit agir.
 */
export async function listOrders(shopId: string, tab: Tab, page: number): Promise<OrderPage> {
  const pages = await Promise.all(TAB_STATUSES[tab].map((status) => fetchPage(shopId, status, page)))
  if (pages.length === 1) return pages[0]!
  const items = pages
    .flatMap((p) => p.items)
    .filter((o) => tab !== "TO_HANDLE" || o.status !== "PENDING_PAYMENT" || o.paymentMethod === "CASH_ON_DELIVERY")
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
  return {
    items,
    page,
    size: PAGE_SIZE,
    totalItems: pages.reduce((sum, p) => sum + p.totalItems, 0),
    totalPages: Math.max(...pages.map((p) => p.totalPages)),
  }
}

export function getOrder(shopId: string, orderId: string) {
  return call(() =>
    withRefresh(() => api.commerce.GET("/shops/{shopId}/orders/{orderId}", { params: { path: { shopId, orderId } } })),
  )
}

export function changeStatus(shopId: string, orderId: string, status: OrderStatus) {
  return call(() =>
    withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/orders/{orderId}/status", {
        params: { path: { shopId, orderId } },
        body: { status },
      }),
    ),
  )
}

/** Lien WhatsApp vers un numéro au format E.164 (wa.me attend les chiffres seuls, sans « + »). */
export function whatsappUrl(phone: string, text?: string) {
  const digits = phone.replace(/\D/g, "")
  return `https://wa.me/${digits}${text ? `?text=${encodeURIComponent(text)}` : ""}`
}

/** Vrai si la commande correspond à la saisie : numéro, nom du client ou téléphone (espaces ignorés). */
export function matchesSearch(order: OrderSummary, term: string) {
  const needle = term.trim().toLowerCase()
  if (!needle) return true
  const digits = needle.replace(/\D/g, "")
  return (
    order.number.toLowerCase().includes(needle) ||
    (order.customerName ?? "").toLowerCase().includes(needle) ||
    (digits.length > 0 && order.customerPhone.replace(/\D/g, "").includes(digits))
  )
}

/** Statuts que le commerçant peut donner : le remboursement a son propre parcours. */
export type ActionStatus = Exclude<OrderStatus, "PENDING_PAYMENT" | "REFUNDED">
export const isAction = (status: OrderStatus): status is ActionStatus =>
  status !== "PENDING_PAYMENT" && status !== "REFUNDED"

/** Statuts qui demandent une confirmation : l'action est définitive. */
export const NEEDS_CONFIRMATION: OrderStatus[] = ["CANCELLED"]
