import { messages } from "@butiki/i18n"
import { fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import type { PricedCart } from "../lib/cart"
import { emptyDraft, storeDraft } from "../lib/checkout"

const saveCart = vi.fn()
const validateCart = vi.fn()
vi.mock("../app/boutique/[slug]/(shop)/panier/actions", () => ({
  saveCart: (...args: unknown[]) => saveCart(...args),
  validateCart: (...args: unknown[]) => validateCart(...args),
}))
const quoteCart = vi.fn()
const placeOrder = vi.fn()
vi.mock("../app/boutique/[slug]/(shop)/commande/actions", () => ({
  quoteCart: (...args: unknown[]) => quoteCart(...args),
  placeOrder: (...args: unknown[]) => placeOrder(...args),
}))
const push = vi.fn()
vi.mock("next/navigation", () => ({ useRouter: () => ({ push }) }))

const { CartProvider } = await import("./cart-provider")
const { CartView } = await import("./cart-view")
const { CheckoutPayment } = await import("./checkout-payment")

const CART_ID = "6f9619ff-8b86-4011-b42d-00c04fc964ff"
const checkoutLabels = messages.fr.vitrine.checkout

const cart = (overrides: Partial<PricedCart> = {}): PricedCart => ({
  cartId: CART_ID,
  ready: true,
  totalAmount: 10_000,
  currency: "XOF",
  itemCount: 2,
  payableAmount: 10_000,
  lines: [
    { productId: "p1", name: "Pagne wax", unitPriceAmount: 5000, quantity: 2, totalAmount: 10_000, status: "OK" },
  ],
  ...overrides,
})
// Total et remise viennent du serveur : les montants ci-dessous ne sont pas recalculés par les composants.
const discounted = cart({
  discount: { code: "BIENVENUE", kind: "PERCENT", percentOff: 10 },
  discountAmount: 1_000,
  payableAmount: 9_000,
})

beforeEach(() => {
  window.localStorage.clear()
  window.sessionStorage.clear()
  window.localStorage.setItem(
    "butiki.panier.chez-awa",
    JSON.stringify({ cartId: CART_ID, lines: [{ productId: "p1", quantity: 2, seenPriceAmount: 5000 }] }),
  )
  for (const mock of [saveCart, validateCart, quoteCart, placeOrder, push]) mock.mockReset()
  saveCart.mockResolvedValue({ ok: true, cart: cart() })
})

function inShop(children: React.ReactNode) {
  render(
    <CartProvider
      slug="chez-awa"
      locale="fr"
      country="CI"
      currency="XOF"
      labels={{ cart: messages.fr.vitrine.cart, product: messages.fr.vitrine.product }}
    >
      {children}
    </CartProvider>,
  )
}

const storedCart = () => JSON.parse(window.localStorage.getItem("butiki.panier.chez-awa")!)

async function applyCode(code: string) {
  fireEvent.change(await screen.findByLabelText("Code promo"), { target: { value: code } })
  fireEvent.click(screen.getByRole("button", { name: "Appliquer" }))
}

it("applique un code : remise et total tels que renvoyés par le serveur, code gardé", async () => {
  inShop(<CartView />)
  await screen.findByText("Pagne wax")
  saveCart.mockResolvedValue({ ok: true, cart: discounted })

  await applyCode("bienvenue")

  expect(await screen.findByText("Remise (BIENVENUE)")).toBeInTheDocument()
  expect(saveCart).toHaveBeenLastCalledWith("chez-awa", CART_ID, expect.any(Array), "bienvenue")
  expect(screen.getByText(/−\s*1\s?000/)).toBeInTheDocument()
  // Le total affiché est payableAmount du serveur (9 000), pas un calcul local.
  const total = screen.getByText("Total").parentElement!
  expect(total).toHaveTextContent(/9\s?000/)
  expect(screen.getByText("Le code BIENVENUE est appliqué.")).toBeInTheDocument()
  expect(storedCart().promoCode).toBe("bienvenue")
})

it("retire le code : le panier est recalculé sans code et la remise disparaît", async () => {
  window.localStorage.setItem(
    "butiki.panier.chez-awa",
    JSON.stringify({
      cartId: CART_ID,
      lines: [{ productId: "p1", quantity: 2 }],
      promoCode: "BIENVENUE",
      priced: discounted,
    }),
  )
  saveCart.mockResolvedValue({ ok: true, cart: discounted })
  inShop(<CartView />)
  await screen.findByText("Remise (BIENVENUE)")
  saveCart.mockResolvedValue({ ok: true, cart: cart() })

  fireEvent.click(screen.getByRole("button", { name: "Retirer le code" }))

  await waitFor(() => expect(screen.queryByText("Remise (BIENVENUE)")).not.toBeInTheDocument())
  expect(saveCart).toHaveBeenLastCalledWith("chez-awa", CART_ID, expect.any(Array))
  expect(storedCart().promoCode).toBeUndefined()
  expect(screen.getByLabelText("Code promo")).toHaveValue("")
})

it("garde le code au rechargement et le renvoie à Commerce", async () => {
  window.localStorage.setItem(
    "butiki.panier.chez-awa",
    JSON.stringify({ cartId: CART_ID, lines: [{ productId: "p1", quantity: 2 }], promoCode: "BIENVENUE" }),
  )
  saveCart.mockResolvedValue({ ok: true, cart: discounted })
  inShop(<CartView />)

  expect(await screen.findByText("Remise (BIENVENUE)")).toBeInTheDocument()
  expect(saveCart).toHaveBeenCalledWith("chez-awa", CART_ID, expect.any(Array), "BIENVENUE")
  expect(screen.getByLabelText("Code promo")).toHaveValue("BIENVENUE")
})

const reasons = [
  ["invalid", undefined, "Ce code n’est pas valable."],
  ["not-started", undefined, "Ce code n’est pas encore valable."],
  ["expired", undefined, "Ce code n’est plus valable."],
  ["min-not-reached", 20_000, /Ce code demande une commande d’au moins 20\s?000/],
  ["exhausted", undefined, "Ce code a déjà été utilisé le nombre de fois autorisé."],
  ["customer-limit", undefined, "Vous avez déjà utilisé ce code."],
] as const

it.each(reasons)("affiche le motif %s dans une alerte, sans remise", async (reason, minOrderAmount, text) => {
  inShop(<CartView />)
  await screen.findByText("Pagne wax")
  saveCart.mockResolvedValue({ ok: true, cart: cart({ promoProblem: { reason, minOrderAmount } }) })

  await applyCode("TEST")

  const alert = await screen.findByText(text)
  expect(alert).toHaveAttribute("role", "alert")
  expect(screen.getByLabelText("Code promo")).toHaveAttribute("aria-invalid", "true")
  expect(screen.queryByText(/^Remise/)).not.toBeInTheDocument()
  expect(screen.getByText("Total").parentElement).toHaveTextContent(/10\s?000/)
})

it("annonce que trop de codes ont été essayés", async () => {
  inShop(<CartView />)
  await screen.findByText("Pagne wax")
  saveCart.mockResolvedValue({ ok: true, cart: cart(), promoTooMany: true })

  await applyCode("TEST")

  expect(await screen.findByRole("alert")).toHaveTextContent("Trop de codes essayés")
})

it("le champ a un libellé, une cible d'au moins 44 px et un message relié", async () => {
  inShop(<CartView />)
  const input = await screen.findByLabelText("Code promo")
  expect(input).toHaveClass("h-11")
  expect(screen.getByRole("button", { name: "Appliquer" })).toHaveClass("h-11")
  expect(screen.getByRole("button", { name: "Appliquer" })).toBeDisabled()
  expect(document.getElementById(input.getAttribute("aria-describedby")!)).toHaveAttribute("role", "alert")
})

const filledDraft = { ...emptyDraft(), name: "Awa K.", phone: "07 12 34 56 78", area: "Cocody", district: "Riviera 2" }
const quoted = (extra: Partial<PricedCart> = {}) =>
  cart({
    delivery: { method: "HOME", area: "Cocody", zoneName: "Abidjan nord", feeAmount: 1500, free: false, delay: "2 h" },
    ...extra,
  })

function payment() {
  inShop(
    <CheckoutPayment
      slug="chez-awa"
      shopName="Chez Awa"
      labels={checkoutLabels}
      paymentMethods={["CASH_ON_DELIVERY"]}
    />,
  )
}

it("Paiement : montre la remise, le total du serveur et envoie le code accepté", async () => {
  window.localStorage.setItem(
    "butiki.panier.chez-awa",
    JSON.stringify({
      cartId: CART_ID,
      lines: [{ productId: "p1", quantity: 2, seenPriceAmount: 5000 }],
      promoCode: "bienvenue",
    }),
  )
  storeDraft("chez-awa", filledDraft)
  quoteCart.mockResolvedValue({ ok: true, cart: quoted({ ...discounted, payableAmount: 10_500 }) })
  placeOrder.mockResolvedValue({ ok: true, order: { id: "o1" } })
  payment()

  expect(await screen.findByText("Remise (BIENVENUE)")).toBeInTheDocument()
  expect(quoteCart).toHaveBeenCalledWith("chez-awa", CART_ID, { method: "HOME", area: "Cocody" }, "bienvenue")
  const confirm = await screen.findByRole("button", { name: "Confirmer la commande" })
  await waitFor(() => expect(confirm).toBeEnabled())
  fireEvent.click(confirm)

  await waitFor(() => expect(placeOrder).toHaveBeenCalledTimes(1))
  expect(placeOrder.mock.calls[0]![0]).toMatchObject({ promoCode: "BIENVENUE", expectedPayableAmount: 10_500 })
})

it("Paiement : un code refusé à la commande réaffiche le panier sans remise, avec le motif, sans perdre la saisie", async () => {
  window.localStorage.setItem(
    "butiki.panier.chez-awa",
    JSON.stringify({
      cartId: CART_ID,
      lines: [{ productId: "p1", quantity: 2, seenPriceAmount: 5000 }],
      promoCode: "BIENVENUE",
    }),
  )
  storeDraft("chez-awa", filledDraft)
  quoteCart.mockImplementation(async (_s: string, _c: string, _d: unknown, promo?: string) => ({
    ok: true,
    cart: promo ? quoted({ ...discounted, payableAmount: 10_500 }) : quoted({ payableAmount: 11_500 }),
  }))
  placeOrder.mockResolvedValue({
    ok: false,
    reason: "promo-rejected",
    promoReason: "exhausted",
    cart: quoted({ payableAmount: 11_500 }),
  })
  payment()
  const confirm = await screen.findByRole("button", { name: "Confirmer la commande" })
  await waitFor(() => expect(confirm).toBeEnabled())
  fireEvent.click(confirm)

  const alert = await screen.findByRole("alert")
  await waitFor(() => expect(alert).toHaveTextContent("Ce code a déjà été utilisé le nombre de fois autorisé."))
  expect(alert).toHaveTextContent("Votre commande n’a pas été passée")
  await waitFor(() => expect(screen.queryByText(/^Remise/)).not.toBeInTheDocument())
  expect(screen.getByText(/Vous paierez/)).toHaveTextContent(/11\s?500/)
  // La saisie du client est intacte et la commande peut être renvoyée, sans code et avec une nouvelle clé.
  expect(JSON.parse(window.sessionStorage.getItem("butiki.commande.chez-awa")!)).toMatchObject({ name: "Awa K." })
  await waitFor(() =>
    expect(quoteCart).toHaveBeenLastCalledWith("chez-awa", CART_ID, { method: "HOME", area: "Cocody" }),
  )
  await waitFor(() => expect(screen.getByRole("button", { name: "Confirmer la commande" })).toBeEnabled())
  fireEvent.click(screen.getByRole("button", { name: "Confirmer la commande" }))
  await waitFor(() => expect(placeOrder).toHaveBeenCalledTimes(2))
  expect(placeOrder.mock.calls[1]![0].promoCode).toBeUndefined()
  expect(placeOrder.mock.calls[1]![0].idempotencyKey).not.toBe(placeOrder.mock.calls[0]![0].idempotencyKey)
})

it("Paiement : l'écart de montant reste annoncé comme avant", async () => {
  storeDraft("chez-awa", filledDraft)
  quoteCart.mockResolvedValue({ ok: true, cart: quoted({ payableAmount: 11_500 }) })
  placeOrder.mockResolvedValue({ ok: false, reason: "total-changed", payableAmount: 12_000 })
  payment()
  const confirm = await screen.findByRole("button", { name: "Confirmer la commande" })
  await waitFor(() => expect(confirm).toBeEnabled())
  fireEvent.click(confirm)

  expect(await screen.findByRole("alert")).toHaveTextContent("Le total a changé")
})
