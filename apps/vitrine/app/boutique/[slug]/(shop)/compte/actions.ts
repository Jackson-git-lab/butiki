"use server"

import type { CommerceComponents } from "@butiki/api-client"
import { buyerSession, callBuyer, signOutBuyer } from "../../../../../lib/buyer"
import type { Result } from "../../../../../lib/api-session"
import type { BuyerAddress } from "../../../../../lib/checkout"
import { confirmCode, confirmFactor, requestCode, type Channel, type Proof } from "../../../../../lib/sign-in"

type Schemas = CommerceComponents["schemas"]
export type BuyerOrderPage = Schemas["BuyerOrderPage"]
export type BuyerOrderSummary = Schemas["BuyerOrderSummary"]
export type BuyerOrder = Schemas["PlacedOrderResponse"]
export type Start = { step: "identify" | "factor" | "account"; phoneOpen: boolean }

const SLUG = /^[a-z0-9-]{1,63}$/
const UUID = /^[0-9a-f-]{36}$/i
const invalid = { ok: false, failure: { code: "unavailable" } } as const

/** Où en est la personne en arrivant : pas connectée, second facteur à saisir, ou connectée. */
export async function startAccount(): Promise<Result<Start>> {
  const methods = await buyerSession.call<{ phone?: boolean }>("/auth/methods")
  const phoneOpen = !methods.ok || methods.data.phone !== false
  const me = await callBuyer<{ mfaRequired?: boolean }>("/me")
  if (me.ok) return { ok: true, data: { step: me.data.mfaRequired ? "factor" : "account", phoneOpen } }
  return me.failure.code === "auth.required" ? { ok: true, data: { step: "identify", phoneOpen } } : me
}

export async function sendCode(channel: Channel, address: string, locale: string): Promise<Result<unknown>> {
  return requestCode(buyerSession, channel, address, locale)
}

export async function verifyCode(
  channel: Channel,
  address: string,
  code: string,
): Promise<Result<{ factor: boolean }>> {
  return confirmCode(buyerSession, channel, address, code, "STOREFRONT")
}

export async function verifyFactor(proof: Proof): Promise<Result<unknown>> {
  return confirmFactor(buyerSession, proof)
}

export async function loadOrders(slug: string, page: number): Promise<Result<BuyerOrderPage>> {
  if (!SLUG.test(slug) || !Number.isInteger(page) || page < 0) return invalid
  return callBuyer(`/orders/mine?shop=${slug}&page=${page}`)
}

export async function loadOrder(slug: string, orderId: string): Promise<Result<BuyerOrder>> {
  if (!SLUG.test(slug) || !UUID.test(orderId)) return invalid
  return callBuyer(`/orders/mine/${orderId}?shop=${slug}`)
}

export async function loadAddresses(slug: string): Promise<Result<BuyerAddress[]>> {
  if (!SLUG.test(slug)) return invalid
  return callBuyer(`/orders/mine/addresses?shop=${slug}`)
}

export async function signOut(): Promise<void> {
  await signOutBuyer()
}
