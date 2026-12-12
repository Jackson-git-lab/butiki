import type { TrackedOrder } from "./storefront"

type Status = TrackedOrder["status"]

export interface TrackingStep {
  status: Status
  /** Date du passage à ce statut ; absent pour une étape à venir. */
  at?: string
  state: "done" | "current" | "todo"
}

/** Déroulé normal d'une commande ; « paiement reçu » n'y figure que si la commande y est passée (paiement en ligne). */
const HAPPY_PATH: Status[] = ["PENDING_PAYMENT", "PAID", "PREPARING", "SHIPPED", "DELIVERED"]

/**
 * Les étapes à afficher : celles que la commande a franchies, avec leur date, puis celles qui restent. Une commande
 * annulée ou remboursée s'arrête là : rien n'est annoncé après.
 */
export function trackingSteps(order: Pick<TrackedOrder, "status" | "history">): TrackingStep[] {
  const reached = order.history.map((step, index) => ({
    status: step.status,
    at: step.at,
    state: index === order.history.length - 1 ? ("current" as const) : ("done" as const),
  }))
  if (order.status === "CANCELLED" || order.status === "REFUNDED" || order.status === "DELIVERED") {
    // Livrée : tout est fait, la dernière étape reste « en cours » pour la lecture d'écran, sans suite.
    return reached
  }
  const position = HAPPY_PATH.indexOf(order.status)
  const seen = new Set(reached.map((step) => step.status))
  const upcoming = HAPPY_PATH.slice(position + 1)
    .filter((status) => status !== "PAID" && !seen.has(status))
    .map((status) => ({ status, at: undefined, state: "todo" as const }))
  return [...reached, ...upcoming]
}

/** Clé du texte du statut : le retrait à la boutique n'est ni « expédié » ni « livré ». */
export function statusLabelKey(status: Status, method: TrackedOrder["deliveryMethod"]) {
  return method === "PICKUP" && (status === "SHIPPED" || status === "DELIVERED")
    ? (`${status}_PICKUP` as const)
    : status
}
