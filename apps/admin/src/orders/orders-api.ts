import type { CommerceComponents } from "@butiki/api-client"
import { api } from "../api"

type Schemas = CommerceComponents["schemas"]
export type OrderSearch = Schemas["SupportOrderSearch"]
export type OrderSummary = Schemas["SupportOrderSummary"]
export type OrderDetail = Schemas["SupportOrderDetail"]

/** Refus de l'API : seul le statut sert à choisir le message (le texte du serveur n'est jamais affiché). */
export class OrdersError extends Error {
  constructor(readonly status: number) {
    super(`HTTP ${status}`)
  }
}

function unwrap<T>({ data, response }: { data?: T; response: Response }): T {
  if (!response.ok || !data) throw new OrdersError(response.status)
  return data
}

export const searchOrders = async (body: OrderSearch) =>
  unwrap(await api.commerce.POST("/admin/orders/search", { body })).items

export const getOrder = async (shopId: string, orderId: string) =>
  unwrap(await api.commerce.GET("/admin/orders/{shopId}/{orderId}", { params: { path: { shopId, orderId } } }))
