import { messages } from "@butiki/i18n"
import { render, screen, within } from "@testing-library/react"
import { createTranslator } from "next-intl"
import { beforeEach, expect, it, vi } from "vitest"

vi.mock("next-intl/server", () => ({
  getLocale: async () => "fr",
  getTranslations: async (namespace: string) =>
    createTranslator({ locale: "fr", messages: messages.fr, namespace: namespace as never }),
}))
vi.mock("next/navigation", () => ({
  notFound: () => {
    throw new Error("NEXT_NOT_FOUND")
  },
}))
const loadTracking = vi.fn()
vi.mock("../../../../../../lib/storefront", () => ({
  loadShop: async () => ({ slug: "chez-awa", name: "Chez Awa", published: true, country: "CI", currency: "XOF" }),
  loadTracking: (token: string) => loadTracking(token),
}))

const { default: TrackingPage, generateMetadata } = await import("./page")
const TOKEN = "AbCdEfGhIjKlMnOpQrStUvWxYz0123456789-_AbCde"
const params = (slug = "chez-awa") => ({ params: Promise.resolve({ slug, token: TOKEN }) })

const order = (overrides = {}) => ({
  number: "1049",
  status: "PREPARING",
  history: [
    { status: "PENDING_PAYMENT", at: "2026-12-10T10:00:00Z" },
    { status: "PREPARING", at: "2026-12-10T11:30:00Z" },
  ],
  shopName: "Chez Awa",
  shopSlug: "chez-awa",
  itemCount: 3,
  items: [
    { name: "Pagne wax", variantLabel: "Rouge", quantity: 2 },
    { name: "Foulard", quantity: 1 },
  ],
  totalAmount: 14_500,
  currency: "XOF",
  deliveryMethod: "HOME",
  ...overrides,
})

beforeEach(() => loadTracking.mockReset())

it("montre le statut en clair, les étapes datées, les articles et le total", async () => {
  loadTracking.mockResolvedValue({ kind: "found", order: order() })
  render(await TrackingPage(params()))

  expect(screen.getByRole("heading", { level: 1, name: "Commande n° 1049" })).toBeInTheDocument()
  expect(screen.getByText("Commandée chez Chez Awa")).toBeInTheDocument()
  const steps = within(screen.getByRole("list", { name: "Avancement de la commande" })).getAllByRole("listitem")
  expect(steps.map((s) => s.textContent)).toEqual([
    expect.stringContaining("Commande reçue"),
    expect.stringContaining("En préparation"),
    expect.stringContaining("En cours de livraison"),
    expect.stringContaining("Livrée"),
  ])
  expect(steps[1]).toHaveAttribute("aria-current", "step")
  expect(steps[0]!.querySelector("time")).toHaveAttribute("dateTime", "2026-12-10T10:00:00Z")
  expect(screen.getByText("Pagne wax (Rouge) × 2")).toBeInTheDocument()
  expect(screen.getByText("Foulard × 1")).toBeInTheDocument()
  expect(screen.getByText(/3 articles/)).toBeInTheDocument()
  expect(screen.getByText("Livraison à domicile")).toBeInTheDocument()
  expect(screen.getByText(/14\s?500/)).toBeInTheDocument()
})

it("dit « retirée » et non « livrée » pour un retrait à la boutique", async () => {
  loadTracking.mockResolvedValue({
    kind: "found",
    order: order({
      status: "DELIVERED",
      deliveryMethod: "PICKUP",
      history: [
        { status: "PENDING_PAYMENT", at: "2026-12-10T10:00:00Z" },
        { status: "DELIVERED", at: "2026-12-11T09:00:00Z" },
      ],
    }),
  })
  render(await TrackingPage(params()))

  expect(screen.getAllByText("Retirée").length).toBeGreaterThan(0)
  expect(screen.queryByText("Livrée")).not.toBeInTheDocument()
})

it("un jeton inconnu et un lien d'une autre boutique donnent la même page introuvable", async () => {
  loadTracking.mockResolvedValue({ kind: "missing" })
  await expect(TrackingPage(params())).rejects.toThrow("NEXT_NOT_FOUND")

  loadTracking.mockResolvedValue({ kind: "found", order: order({ shopSlug: "autre-boutique" }) })
  await expect(TrackingPage(params())).rejects.toThrow("NEXT_NOT_FOUND")
})

it("ne propose le désabonnement qu'au client qui reçoit les offres", async () => {
  loadTracking.mockResolvedValue({ kind: "found", order: order() })
  const { unmount } = render(await TrackingPage(params()))
  expect(screen.queryByRole("link", { name: "Ne plus recevoir les offres par SMS" })).not.toBeInTheDocument()
  unmount()

  loadTracking.mockResolvedValue({ kind: "found", order: order({ smsStopToken: "jeton-stop" }) })
  render(await TrackingPage(params()))
  expect(screen.getByRole("link", { name: "Ne plus recevoir les offres par SMS" })).toHaveAttribute(
    "href",
    "/stop/jeton-stop",
  )
})

it("trop de tentatives : demande de patienter", async () => {
  loadTracking.mockResolvedValue({ kind: "busy" })
  render(await TrackingPage(params()))

  expect(screen.getByRole("heading", { name: "Trop de tentatives" })).toBeInTheDocument()
})

it("n'est ni indexée ni suivie, et ne transmet pas son adresse", async () => {
  expect(await generateMetadata()).toMatchObject({ robots: { index: false, follow: false }, referrer: "no-referrer" })
})
