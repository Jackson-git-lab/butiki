import { messages } from "@butiki/i18n"
import { fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import type { PricedCart } from "../lib/cart"

const saveCart = vi.fn()
const validateCart = vi.fn()
vi.mock("../app/boutique/[slug]/(shop)/panier/actions", () => ({
  saveCart: (...args: unknown[]) => saveCart(...args),
  validateCart: (...args: unknown[]) => validateCart(...args),
}))

const { CartProvider } = await import("./cart-provider")
const { CartView } = await import("./cart-view")

const priced = (status: "OK" | "INSUFFICIENT_STOCK", quantity: number): PricedCart => ({
  cartId: "c1",
  ready: status === "OK",
  totalAmount: 1000 * quantity,
  currency: "XOF",
  itemCount: quantity,
  lines: [
    {
      productId: "p1",
      name: "Attiéké",
      unitPriceAmount: 1000,
      quantity,
      totalAmount: 1000 * quantity,
      status,
      available: status === "OK" ? undefined : 1,
    },
  ],
})

beforeEach(() => {
  window.localStorage.clear()
  window.localStorage.setItem(
    "butiki.panier.chez-awa",
    JSON.stringify({ cartId: "c1", lines: [{ productId: "p1", quantity: 2, seenPriceAmount: 1000 }] }),
  )
  saveCart.mockReset()
  validateCart.mockReset()
})

function renderCart() {
  render(
    <CartProvider
      slug="chez-awa"
      locale="fr"
      country="CI"
      currency="XOF"
      labels={{ cart: messages.fr.vitrine.cart, product: messages.fr.vitrine.product }}
    >
      <CartView whatsapp="2250712345678" />
    </CartProvider>,
  )
}

it("signale un stock insuffisant à la validation et propose d'ajuster la quantité", async () => {
  saveCart.mockImplementation(async (_slug: string, _id: string, lines: { quantity: number }[]) => ({
    ok: true,
    cart: priced("OK", lines[0]?.quantity ?? 0),
  }))
  validateCart.mockResolvedValue({ ok: false, cart: priced("INSUFFICIENT_STOCK", 2) })
  renderCart()

  expect(await screen.findByText("Attiéké")).toBeInTheDocument()
  fireEvent.click(screen.getByRole("button", { name: "Valider le panier" }))

  expect(await screen.findByText("1 seul disponible.")).toBeInTheDocument()
  expect(screen.getByRole("status")).toHaveTextContent("Certains articles ont changé")
  fireEvent.click(screen.getByRole("button", { name: "Passer à 1" }))

  await waitFor(() =>
    expect(saveCart).toHaveBeenLastCalledWith("chez-awa", "c1", [
      { productId: "p1", quantity: 1, seenPriceAmount: 1000 },
    ]),
  )
  validateCart.mockResolvedValue({ ok: true, cart: priced("OK", 1) })
  fireEvent.click(screen.getByRole("button", { name: "Valider le panier" }))
  expect(await screen.findByRole("link", { name: "Commander sur WhatsApp" })).toBeInTheDocument()
})

it("garde le panier affiché hors connexion", async () => {
  saveCart.mockRejectedValue(new TypeError("Failed to fetch"))
  renderCart()

  expect(await screen.findByText(/Pas de connexion/)).toBeInTheDocument()
  expect(screen.getByRole("button", { name: "Valider le panier" })).toBeDisabled()
})
