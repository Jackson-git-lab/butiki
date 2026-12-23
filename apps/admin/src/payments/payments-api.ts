import type { PaymentsComponents, PaymentsPaths } from "@butiki/api-client"
import { api } from "../api"

type Schemas = PaymentsComponents["schemas"]
export type Summary = Schemas["AdminSummary"]
export type Transaction = Schemas["AdminTransaction"]
export type TransactionDetail = Schemas["AdminTransactionDetail"]
export type Payout = Schemas["AdminPayout"]
export type Refund = Schemas["AdminRefund"]
export type PlatformPayout = Schemas["AdminPlatformPayout"]
export type Page<T> = { items: T[]; hasMore: boolean; limit: number; offset: number }

type Query<P extends keyof PaymentsPaths> = NonNullable<NonNullable<PaymentsPaths[P]["get"]>["parameters"]["query"]>

/** Refus de l'API : seul le statut sert à choisir le message (le texte du serveur n'est jamais affiché). */
export class PaymentsError extends Error {
  constructor(readonly status: number) {
    super(`HTTP ${status}`)
  }
}

function unwrap<T>({ data, response }: { data?: T; response: Response }): T {
  if (!response.ok || !data) throw new PaymentsError(response.status)
  return data
}

export const getSummary = async () => unwrap(await api.payments.GET("/admin/payments/summary"))

export const listTransactions = async (query: Query<"/admin/payments/transactions">) =>
  unwrap(await api.payments.GET("/admin/payments/transactions", { params: { query } }))

export const listPayouts = async (query: Query<"/admin/payments/payouts">) =>
  unwrap(await api.payments.GET("/admin/payments/payouts", { params: { query } }))

export const listRefunds = async (query: Query<"/admin/payments/refunds">) =>
  unwrap(await api.payments.GET("/admin/payments/refunds", { params: { query } }))

export const listPlatformPayouts = async (query: Query<"/admin/payments/platform-payouts">) =>
  unwrap(await api.payments.GET("/admin/payments/platform-payouts", { params: { query } }))

export const getTransaction = async (shopId: string, id: string) =>
  unwrap(
    await api.payments.GET("/admin/payments/shops/{shopId}/transactions/{id}", {
      params: { path: { shopId, id } },
    }),
  )
