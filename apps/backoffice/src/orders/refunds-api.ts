import type { CommerceComponents, PaymentsComponents } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { currentAccount, withRefresh } from "../onboarding/shop-api"
import type { OrderDetail } from "./orders-api"

export type Refund = PaymentsComponents["schemas"]["RefundResponse"]
export type RefundRequest = CommerceComponents["schemas"]["RefundRequest"]
export type RefundMode = RefundRequest["mode"]

/** Seul le propriétaire rembourse et lit les remboursements. */
export async function isShopOwner() {
  const account = await currentAccount()
  return account?.roles?.includes("SHOP_OWNER") ?? false
}

export function refundOrder(shopId: string, orderId: string, body: RefundRequest) {
  return call(() =>
    withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/orders/{orderId}/refund", { params: { path: { shopId, orderId } }, body }),
    ),
  )
}

/** Remboursements suivis par Paiements pour cette commande (la liste de la boutique est limitée aux plus récents). */
export async function orderRefunds(shopId: string, orderId: string) {
  const refunds = await call(() =>
    withRefresh(() => api.payments.GET("/shops/{shopId}/refunds", { params: { path: { shopId } } })),
  )
  return refunds.filter((refund) => refund.orderId === orderId)
}

/** Mode demandé lors du remboursement de la commande, noté comme motif dans son historique. */
export function refundedAs(order: OrderDetail): RefundMode | undefined {
  const reason = order.history[order.history.length - 1]?.reason
  return order.status === "REFUNDED" && (reason === "TRANSFER_FROM_STORE" || reason === "DECLARED_BY_MERCHANT")
    ? reason
    : undefined
}

/**
 * Modes que l'API accepte pour cette commande. Le transfert suppose un paiement en ligne reçu. Après un transfert
 * demandé, la déclaration n'est proposée que s'il est bloqué et que rien n'est parti : sinon le client risque d'être
 * remboursé deux fois.
 */
export function refundModes(order: OrderDetail, refunds: Refund[] | undefined): RefundMode[] {
  const online = order.paymentMethod !== "CASH_ON_DELIVERY"
  if (order.status === "REFUNDED") {
    const blocked =
      refundedAs(order) === "TRANSFER_FROM_STORE" &&
      !!refunds?.length &&
      refunds.every((r) => r.status === "BLOCKED" && r.blockedReason !== "REVIEW_REQUIRED")
    return blocked ? ["DECLARED_BY_MERCHANT"] : []
  }
  if (online && ["PAID", "PREPARING", "SHIPPED", "DELIVERED"].includes(order.status))
    return ["TRANSFER_FROM_STORE", "DECLARED_BY_MERCHANT"]
  return !online && order.status === "DELIVERED" ? ["DECLARED_BY_MERCHANT"] : []
}
