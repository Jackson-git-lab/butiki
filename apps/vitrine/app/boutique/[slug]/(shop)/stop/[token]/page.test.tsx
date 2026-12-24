import { messages } from "@butiki/i18n"
import { fireEvent, render, screen } from "@testing-library/react"
import { createTranslator, NextIntlClientProvider } from "next-intl"
import { beforeEach, expect, it, vi } from "vitest"

vi.mock("next-intl/server", () => ({
  getTranslations: async (namespace: string) =>
    createTranslator({ locale: "fr", messages: messages.fr, namespace: namespace as never }),
}))
vi.mock("next/navigation", () => ({
  notFound: () => {
    throw new Error("NEXT_NOT_FOUND")
  },
}))
const load = vi.fn()
const unsubscribe = vi.fn()
vi.mock("../../../../../../lib/sms-subscription", () => ({
  loadSmsSubscription: (...args: unknown[]) => load(...args),
  unsubscribeSms: (...args: unknown[]) => unsubscribe(...args),
}))

const { default: StopPage } = await import("./page")
const open = async () =>
  render(
    <NextIntlClientProvider locale="fr" messages={messages.fr}>
      {await StopPage({ params: Promise.resolve({ slug: "chez-awa", token: "jeton" }) })}
    </NextIntlClientProvider>,
  )

beforeEach(() => {
  load.mockReset().mockResolvedValue({ shopName: "Chez Awa", subscribed: true })
  unsubscribe.mockReset()
})

it("ne désabonne qu'au geste du client", async () => {
  unsubscribe.mockResolvedValue({ shopName: "Chez Awa", subscribed: false })
  await open()
  expect(unsubscribe).not.toHaveBeenCalled()

  fireEvent.click(screen.getByRole("button", { name: "Me désabonner" }))

  expect(await screen.findByRole("status")).toHaveTextContent("Chez Awa ne vous enverra plus")
  expect(unsubscribe).toHaveBeenCalledWith("chez-awa", "jeton")
})

it("dit l'échec et laisse réessayer", async () => {
  unsubscribe.mockRejectedValue(new Error("API 503"))
  await open()

  fireEvent.click(screen.getByRole("button", { name: "Me désabonner" }))

  expect(await screen.findByRole("alert")).toBeInTheDocument()
  expect(screen.getByRole("button", { name: "Me désabonner" })).toBeEnabled()
})

it("un lien inconnu donne une page introuvable", async () => {
  load.mockResolvedValue(null)
  await expect(open()).rejects.toThrow("NEXT_NOT_FOUND")
})
