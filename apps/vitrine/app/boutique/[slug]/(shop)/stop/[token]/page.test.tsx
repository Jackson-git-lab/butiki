import { messages } from "@butiki/i18n"
import { render, screen } from "@testing-library/react"
import { createTranslator } from "next-intl"
import { beforeEach, expect, it, vi } from "vitest"

vi.mock("next-intl/server", () => ({
  getTranslations: async (namespace: string) =>
    createTranslator({ locale: "fr", messages: messages.fr, namespace: namespace as never }),
}))
vi.mock("next/navigation", () => ({
  notFound: () => {
    throw new Error("NEXT_NOT_FOUND")
  },
  redirect: (url: string) => {
    throw new Error(`NEXT_REDIRECT ${url}`)
  },
}))
const load = vi.fn()
const unsubscribe = vi.fn()
vi.mock("../../../../../../lib/sms-subscription", () => ({
  loadSmsSubscription: (...args: unknown[]) => load(...args),
  unsubscribeSms: (...args: unknown[]) => unsubscribe(...args),
}))

const { default: StopPage } = await import("./page")
const { stopSmsOffers } = await import("./actions")
const open = async (query: { echec?: string } = {}) =>
  render(
    await StopPage({
      params: Promise.resolve({ slug: "chez-awa", token: "jeton" }),
      searchParams: Promise.resolve(query),
    }),
  )

beforeEach(() => {
  load.mockReset().mockResolvedValue({ shopName: "Chez Awa", subscribed: true })
  unsubscribe.mockReset()
})

it("ne désabonne qu'au geste du client", async () => {
  await open()

  expect(screen.getByRole("button", { name: "Me désabonner" })).toBeEnabled()
  expect(unsubscribe).not.toHaveBeenCalled()
})

it("désabonne puis recharge la page", async () => {
  unsubscribe.mockResolvedValue({ shopName: "Chez Awa", subscribed: false })

  await expect(stopSmsOffers("chez-awa", "jeton")).rejects.toThrow(/NEXT_REDIRECT \/stop\/jeton$/)
  expect(unsubscribe).toHaveBeenCalledWith("chez-awa", "jeton")
})

it("confirme le désabonnement, sans bouton", async () => {
  load.mockResolvedValue({ shopName: "Chez Awa", subscribed: false })
  await open()

  expect(screen.getByRole("status")).toHaveTextContent("Chez Awa ne vous enverra plus")
  expect(screen.queryByRole("button")).not.toBeInTheDocument()
})

it("dit l'échec et laisse réessayer", async () => {
  unsubscribe.mockRejectedValue(new Error("API 503"))
  await expect(stopSmsOffers("chez-awa", "jeton")).rejects.toThrow("/stop/jeton?echec=1")

  await open({ echec: "1" })

  expect(screen.getByRole("alert")).toBeInTheDocument()
  expect(screen.getByRole("button", { name: "Me désabonner" })).toBeEnabled()
})

it("un lien inconnu donne une page introuvable", async () => {
  load.mockResolvedValue(null)
  await expect(open()).rejects.toThrow("NEXT_NOT_FOUND")
})
