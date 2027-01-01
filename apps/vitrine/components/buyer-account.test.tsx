import { messages } from "@butiki/i18n"
import { fireEvent, render, screen, waitFor } from "@testing-library/react"
import { NextIntlClientProvider } from "next-intl"
import { beforeEach, expect, it, vi } from "vitest"

const actions = vi.hoisted(() => ({
  startAccount: vi.fn(),
  sendCode: vi.fn(),
  verifyCode: vi.fn(),
  verifyFactor: vi.fn(),
  loadOrders: vi.fn(),
  loadOrder: vi.fn(),
  loadAddresses: vi.fn(),
  signOut: vi.fn(),
}))
vi.mock("../app/boutique/[slug]/(shop)/compte/actions", () => actions)

const { BuyerAccount } = await import("./buyer-account")

const ok = (data: unknown) => ({ ok: true, data })
const order = {
  id: "o1",
  number: "1001",
  status: "SHIPPED",
  deliveryMethod: "PICKUP",
  createdAt: "2026-12-30T10:00:00Z",
  itemCount: 2,
  payableAmount: 11_500,
  currency: "XOF",
}

const open = () =>
  render(
    <NextIntlClientProvider locale="fr" messages={messages.fr}>
      <BuyerAccount slug="chez-awa" country="SN" shopPhone={null} privacyUrl="https://butiki.ci/confidentialite/" />
    </NextIntlClientProvider>,
  )

beforeEach(() => {
  for (const action of Object.values(actions)) action.mockReset()
  actions.loadOrders.mockResolvedValue(ok({ items: [order], page: 0, totalPages: 1 }))
  actions.loadAddresses.mockResolvedValue(ok([{ area: "Plateau", district: "Centre" }]))
  actions.signOut.mockResolvedValue(undefined)
})

it("montre les commandes et les adresses, puis se déconnecte", async () => {
  actions.startAccount.mockResolvedValue(ok({ step: "account", phoneOpen: false }))
  actions.loadOrder.mockResolvedValue(
    ok({
      currency: "XOF",
      lines: [{ productId: "p1", name: "Pagne", quantity: 2, totalAmount: 11_500 }],
      delivery: { method: "PICKUP" },
    }),
  )
  open()

  expect(await screen.findByRole("heading", { name: /Commande n°\s1001/ })).toBeInTheDocument()
  expect(screen.getByText(/Prête à être retirée/)).toBeInTheDocument()
  expect(await screen.findByText("Centre, Plateau")).toBeInTheDocument()
  expect(screen.getByRole("link", { name: /mes données/ })).toHaveAttribute("href", "/mes-donnees")

  fireEvent.click(screen.getByRole("button", { name: "Voir le détail de la commande 1001" }))
  expect(await screen.findByText("Pagne × 2")).toBeInTheDocument()

  fireEvent.click(screen.getByRole("button", { name: "Se déconnecter" }))
  const title = await screen.findByRole("heading", { name: "Recevoir un code de connexion" })
  await waitFor(() => expect(title).toHaveFocus())
})

it("une session perdue ramène à la connexion, avec le message", async () => {
  actions.startAccount.mockResolvedValue(ok({ step: "account", phoneOpen: false }))
  actions.loadOrders.mockResolvedValue({ ok: false, failure: { code: "auth.required" } })
  open()

  expect(await screen.findByText(/Votre session a expiré/)).toBeInTheDocument()
})

it("demande le second facteur avant toute commande", async () => {
  actions.startAccount.mockResolvedValue(ok({ step: "factor", phoneOpen: false }))
  open()

  expect(await screen.findByLabelText(/Code de l’application/)).toBeInTheDocument()
  expect(actions.loadOrders).not.toHaveBeenCalled()
})
