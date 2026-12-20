import type { Labels } from "./labels"
import { fill } from "./labels"

type PromoLabels = Labels["cart"]["promo"]

const REASONS = {
  invalid: "invalid",
  "not-started": "notStarted",
  expired: "expired",
  "min-not-reached": "minNotReached",
  exhausted: "exhausted",
  "customer-limit": "customerLimit",
} as const

/** Message du motif de refus d'un code ; un motif inconnu est dit « invalide », sans rien révéler de plus. */
export function promoReasonText(
  labels: PromoLabels,
  reason: string | undefined,
  minOrderAmount: number | undefined,
  formatAmount: (amount: number) => string,
) {
  const key = REASONS[reason as keyof typeof REASONS] ?? "invalid"
  return fill(labels.reasons[key], { min: formatAmount(minOrderAmount ?? 0) })
}
