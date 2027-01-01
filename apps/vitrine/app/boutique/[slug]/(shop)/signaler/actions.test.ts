import { beforeEach, expect, it, vi } from "vitest"
import { sendReport } from "./actions"

const visitorFetch = vi.hoisted(() => vi.fn())
const redirect = vi.hoisted(() => vi.fn())
vi.mock("../../../../../lib/visitor", () => ({ visitorFetch }))
vi.mock("next/navigation", () => ({ redirect }))

const PRODUCT = "0190a1b2-0000-7000-8000-000000000001"

function form(values: Record<string, string>) {
  const data = new FormData()
  Object.entries(values).forEach(([key, value]) => data.set(key, value))
  return data
}

beforeEach(() => {
  visitorFetch.mockReset()
  redirect.mockReset()
})

it("envoie le signalement puis le confirme", async () => {
  visitorFetch.mockResolvedValue(new Response(null, { status: 202 }))
  await sendReport(form({ slug: "chez-awa", product: PRODUCT, reason: "FRAUD", comment: "  Faux prix " }))
  const [path, init] = visitorFetch.mock.calls[0]!
  expect(path).toBe("/public/shops/chez-awa/reports")
  expect(JSON.parse(init.body as string)).toEqual({ productId: PRODUCT, reason: "FRAUD", comment: "Faux prix" })
  expect(redirect).toHaveBeenCalledWith("/signaler?envoye=1")
})

it("garde le produit visé quand l'envoi échoue", async () => {
  visitorFetch.mockRejectedValue(new Error("hors ligne"))
  await sendReport(form({ slug: "chez-awa", product: PRODUCT, reason: "OTHER", comment: "" }))
  expect(redirect).toHaveBeenCalledWith(`/signaler?erreur=1&produit=${PRODUCT}`)
})

it("n'appelle pas l'API pour une adresse de boutique invalide", async () => {
  await sendReport(form({ slug: "../x", reason: "OTHER" }))
  expect(visitorFetch).not.toHaveBeenCalled()
  expect(redirect).toHaveBeenCalledWith("/signaler?erreur=1")
})
