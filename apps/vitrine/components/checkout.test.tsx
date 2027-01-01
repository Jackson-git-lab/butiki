import { messages } from "@butiki/i18n"
import { fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import type { PricedCart } from "../lib/cart"
import {
  emptyDraft,
  finishOrder,
  loadReceipt,
  SMS_CONSENT_VERSION,
  storeDraft,
  type PlacedOrder,
} from "../lib/checkout"

const saveCart = vi.fn()
const validateCart = vi.fn()
vi.mock("../app/boutique/[slug]/(shop)/panier/actions", () => ({
  saveCart: (...args: unknown[]) => saveCart(...args),
  validateCart: (...args: unknown[]) => validateCart(...args),
}))
const quoteCart = vi.fn()
const placeOrder = vi.fn()
const savedAddresses = vi.fn()
vi.mock("../app/boutique/[slug]/(shop)/commande/actions", () => ({
  quoteCart: (...args: unknown[]) => quoteCart(...args),
  placeOrder: (...args: unknown[]) => placeOrder(...args),
  savedAddresses: (...args: unknown[]) => savedAddresses(...args),
}))
const push = vi.fn()
vi.mock("next/navigation", () => ({ useRouter: () => ({ push }) }))

const { CartProvider } = await import("./cart-provider")
const { CheckoutDeliveryForm } = await import("./checkout-delivery-form")
const { CheckoutPayment } = await import("./checkout-payment")
const { OrderConfirmation } = await import("./order-confirmation")

const labels = messages.fr.vitrine.checkout
const buyer = messages.fr.vitrine.buyer
const delivery = {
  pickup: true,
  pickupPoints: [],
  zones: [
    { id: "z1", name: "Abidjan nord", areas: ["Cocody", "Bingerville"], feeAmount: 1500, delay: "2 h" },
    { id: "z2", name: "Abidjan sud", areas: ["Koumassi"], feeAmount: 2000, delay: "24 h" },
  ],
}

const cart = (overrides: Partial<PricedCart> = {}): PricedCart => ({
  cartId: "c1",
  ready: true,
  totalAmount: 10_000,
  currency: "XOF",
  itemCount: 2,
  payableAmount: 11_500,
  delivery: { method: "HOME", area: "Cocody", zoneName: "Abidjan nord", feeAmount: 1500, free: false, delay: "2 h" },
  lines: [
    {
      productId: "p1",
      name: "Pagne wax",
      unitPriceAmount: 5000,
      quantity: 2,
      totalAmount: 10_000,
      status: "OK",
    },
  ],
  ...overrides,
})

beforeEach(() => {
  window.localStorage.clear()
  window.sessionStorage.clear()
  window.localStorage.setItem(
    "butiki.panier.chez-awa",
    JSON.stringify({
      cartId: "6f9619ff-8b86-4011-b42d-00c04fc964ff",
      lines: [{ productId: "p1", quantity: 2, seenPriceAmount: 5000 }],
    }),
  )
  for (const mock of [saveCart, validateCart, quoteCart, placeOrder, savedAddresses, push]) mock.mockReset()
  document.cookie = "butiki_client_connu=; max-age=0"
  saveCart.mockResolvedValue({ ok: true, cart: cart() })
  quoteCart.mockResolvedValue({ ok: true, cart: cart() })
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

const filledDraft = { ...emptyDraft(), name: "Awa K.", phone: "07 12 34 56 78", area: "Cocody", district: "Riviera 2" }

it("Livraison : dit quels champs corriger et ne passe pas à l'écran suivant", async () => {
  inShop(<CheckoutDeliveryForm buyer={buyer.checkout} slug="chez-awa" labels={labels} delivery={delivery} />)
  await screen.findByRole("heading", { name: "Livraison", level: 1 })

  fireEvent.change(screen.getByLabelText("Téléphone"), { target: { value: "27 21 23 45 67" } })
  fireEvent.click(screen.getByRole("button", { name: "Continuer vers le paiement" }))

  expect(await screen.findByText(labels.delivery.nameError)).toBeInTheDocument()
  expect(screen.getByText("Indiquez un numéro à 10 chiffres, par exemple 07 12 34 56 78.")).toBeInTheDocument()
  expect(screen.getByText(labels.delivery.areaError)).toBeInTheDocument()
  expect(screen.getByText(labels.delivery.districtError)).toBeInTheDocument()
  expect(push).not.toHaveBeenCalled()
})

it("Livraison : distingue un numéro qui n'est pas un mobile", async () => {
  inShop(<CheckoutDeliveryForm buyer={buyer.checkout} slug="chez-awa" labels={labels} delivery={delivery} />)
  await screen.findByRole("heading", { name: "Livraison", level: 1 })

  fireEvent.change(screen.getByLabelText("Téléphone"), { target: { value: "+225 06 12 34 56 78" } })
  fireEvent.click(screen.getByRole("button", { name: "Continuer vers le paiement" }))

  expect(await screen.findByText(labels.delivery.phoneMobile)).toBeInTheDocument()
})

it("Livraison : garde le brouillon et passe au paiement", async () => {
  inShop(<CheckoutDeliveryForm buyer={buyer.checkout} slug="chez-awa" labels={labels} delivery={delivery} />)
  await screen.findByRole("heading", { name: "Livraison", level: 1 })

  fireEvent.change(screen.getByLabelText("Nom et prénom"), { target: { value: "Awa K." } })
  fireEvent.change(screen.getByLabelText("Téléphone"), { target: { value: "07 12 34 56 78" } })
  fireEvent.change(screen.getByLabelText("Commune"), { target: { value: "Cocody" } })
  fireEvent.change(screen.getByLabelText("Quartier"), { target: { value: "Riviera 2" } })
  fireEvent.click(screen.getByRole("button", { name: "Continuer vers le paiement" }))

  await waitFor(() => expect(push).toHaveBeenCalledWith("/commande/paiement"))
  const saved = JSON.parse(window.sessionStorage.getItem("butiki.commande.chez-awa")!)
  expect(saved).toMatchObject({ name: "Awa K.", method: "HOME", area: "Cocody", district: "Riviera 2" })
})

it("Livraison : un retrait n'a besoin ni de commune ni de quartier", async () => {
  inShop(<CheckoutDeliveryForm buyer={buyer.checkout} slug="chez-awa" labels={labels} delivery={delivery} />)
  await screen.findByRole("heading", { name: "Livraison", level: 1 })

  fireEvent.click(screen.getByRole("radio", { name: /Retrait à la boutique/ }))
  expect(screen.queryByLabelText("Commune")).not.toBeInTheDocument()
  const summary = screen.getByRole("region", { name: labels.summary.title })
  expect(summary).toHaveTextContent(labels.summary.pickupFree)
  expect(summary).not.toHaveTextContent(labels.summary.shippingPending)
  fireEvent.change(screen.getByLabelText("Nom et prénom"), { target: { value: "Awa K." } })
  fireEvent.change(screen.getByLabelText("Téléphone"), { target: { value: "0712345678" } })
  fireEvent.click(screen.getByRole("button", { name: "Continuer vers le paiement" }))

  await waitFor(() => expect(push).toHaveBeenCalledWith("/commande/paiement"))
})

it("Livraison : un panier vide renvoie vers les produits", async () => {
  window.localStorage.clear()
  inShop(<CheckoutDeliveryForm buyer={buyer.checkout} slug="chez-awa" labels={labels} delivery={delivery} />)

  expect(await screen.findByText(labels.emptyCart)).toBeInTheDocument()
})

it("Paiement : n'affiche que les moyens de la boutique et le total de Commerce", async () => {
  storeDraft("chez-awa", filledDraft)
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={["CASH_ON_DELIVERY"]} />)

  expect(await screen.findByText("À la livraison")).toBeInTheDocument()
  expect(quoteCart).toHaveBeenCalledWith("chez-awa", "6f9619ff-8b86-4011-b42d-00c04fc964ff", {
    method: "HOME",
    area: "Cocody",
  })
  expect(await screen.findByRole("button", { name: "Confirmer la commande" })).toBeEnabled()
  expect(screen.getByText(/Vous paierez/)).toHaveTextContent("11")
  expect(screen.queryByText("Wave")).not.toBeInTheDocument()
  expect(screen.getByLabelText(/Recevoir les nouveautés/)).not.toBeChecked()
})

it("Paiement : sans moyen proposé, on ne peut pas commander", async () => {
  storeDraft("chez-awa", filledDraft)
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={[]} />)

  expect(await screen.findByText(labels.payment.none)).toBeInTheDocument()
  expect(screen.getByRole("button", { name: "Confirmer la commande" })).toBeDisabled()
})

it("Paiement : envoie la commande, garde l'accusé, vide le panier et passe à la confirmation", async () => {
  storeDraft("chez-awa", { ...filledDraft, smsMarketingConsent: false })
  const order = { id: "o1", number: "1049", totalAmount: 11_500 } as PlacedOrder
  placeOrder.mockResolvedValue({ ok: true, order })
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={["CASH_ON_DELIVERY"]} />)

  fireEvent.click(await screen.findByLabelText(/Recevoir les nouveautés/))
  const confirm = await screen.findByRole("button", { name: "Confirmer la commande" })
  await waitFor(() => expect(confirm).toBeEnabled())
  fireEvent.click(confirm)

  await waitFor(() => expect(push).toHaveBeenCalledWith("/commande/confirmation"))
  expect(placeOrder).toHaveBeenCalledTimes(1)
  expect(placeOrder.mock.calls[0]![0]).toMatchObject({
    slug: "chez-awa",
    expectedPayableAmount: 11_500,
    customer: { name: "Awa K.", phone: "+2250712345678" },
    delivery: { method: "HOME", area: "Cocody", district: "Riviera 2" },
    lines: [{ productId: "p1", quantity: 2, seenPriceAmount: 5000 }],
    smsMarketingConsent: true,
    smsConsentVersion: SMS_CONSENT_VERSION,
  })
  expect(loadReceipt("chez-awa")).toEqual(order)
  expect(JSON.parse(window.localStorage.getItem("butiki.panier.chez-awa")!).lines).toEqual([])
})

it("Paiement : la case SMS est décochée, facultative, et la commande part sans consentement", async () => {
  storeDraft("chez-awa", filledDraft)
  const order = { id: "o2", number: "1050", totalAmount: 11_500 } as PlacedOrder
  placeOrder.mockResolvedValue({ ok: true, order })
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={["CASH_ON_DELIVERY"]} />)

  const box = await screen.findByRole("checkbox", { name: /Recevoir les nouveautés/ })
  expect(box).not.toBeChecked()
  expect(box).not.toBeRequired()
  // Distincte des conditions de vente, mention du droit de retrait, cible tactile : toute la ligne est le libellé.
  expect(screen.getByText(/retirer votre accord/)).toBeInTheDocument()
  expect(box.closest("label")).toHaveClass("min-h-11")
  const confirm = await screen.findByRole("button", { name: "Confirmer la commande" })
  await waitFor(() => expect(confirm).toBeEnabled())
  fireEvent.click(confirm)

  await waitFor(() => expect(push).toHaveBeenCalledWith("/commande/confirmation"))
  const sent = placeOrder.mock.calls[0]![0]
  expect(sent.smsMarketingConsent).toBe(false)
  expect(sent.smsConsentVersion).toBeUndefined()
})

it("Paiement : le libellé de la case est épinglé à sa version", () => {
  // Si ce test échoue, le texte a changé : changer aussi SMS_CONSENT_VERSION (lib/checkout.ts).
  for (const [locale, text] of Object.entries({ fr: messages.fr, en: messages.en })) {
    const t = text.vitrine.checkout.payment
    expect(`${SMS_CONSENT_VERSION}|${locale}|${t.smsConsent}|${t.smsConsentHint}`).toMatchSnapshot()
  }
})

it("Paiement : garde la même clé d'idempotence quand on réessaie après une erreur", async () => {
  storeDraft("chez-awa", filledDraft)
  placeOrder.mockResolvedValue({ ok: false, reason: "failed" })
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={["CASH_ON_DELIVERY"]} />)
  const confirm = await screen.findByRole("button", { name: "Confirmer la commande" })
  await waitFor(() => expect(confirm).toBeEnabled())

  fireEvent.click(confirm)
  expect(await screen.findByRole("alert")).toHaveTextContent("ne sera pas passée deux fois")
  await waitFor(() => expect(confirm).toBeEnabled())
  fireEvent.click(confirm)

  await waitFor(() => expect(placeOrder).toHaveBeenCalledTimes(2))
  expect(placeOrder.mock.calls[1]![0].idempotencyKey).toBe(placeOrder.mock.calls[0]![0].idempotencyKey)
  expect(push).not.toHaveBeenCalled()
})

it("Paiement : annonce un total qui a changé et le recalcule", async () => {
  storeDraft("chez-awa", filledDraft)
  placeOrder.mockResolvedValue({ ok: false, reason: "total-changed", payableAmount: 12_000 })
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={["CASH_ON_DELIVERY"]} />)
  const confirm = await screen.findByRole("button", { name: "Confirmer la commande" })
  await waitFor(() => expect(confirm).toBeEnabled())

  fireEvent.click(confirm)

  expect(await screen.findByRole("alert")).toHaveTextContent("Le total a changé")
  expect(quoteCart).toHaveBeenCalledTimes(2)
})

it("Paiement : un panier à corriger renvoie vers le panier", async () => {
  storeDraft("chez-awa", filledDraft)
  placeOrder.mockResolvedValue({ ok: false, reason: "cart-changed", cart: cart({ ready: false }) })
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={["CASH_ON_DELIVERY"]} />)
  const confirm = await screen.findByRole("button", { name: "Confirmer la commande" })
  await waitFor(() => expect(confirm).toBeEnabled())

  fireEvent.click(confirm)

  expect(await screen.findByRole("link", { name: "Revoir le panier" })).toHaveAttribute("href", "/panier")
})

it("Paiement : sans livraison renseignée, renvoie à l'étape Livraison", async () => {
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={["CASH_ON_DELIVERY"]} />)

  expect(await screen.findByRole("link", { name: labels.payment.fillDelivery })).toHaveAttribute("href", "/commande")
  expect(quoteCart).not.toHaveBeenCalled()
})

const waveCart = () =>
  cart({
    paymentOptions: [
      { method: "CASH_ON_DELIVERY", feeAmount: 0, payableAmount: 11_500 },
      { method: "WAVE", feeAmount: 471, payableAmount: 11_971 },
    ],
  })

it("Paiement : propose Wave, avec ses frais et le total avant de commander", async () => {
  storeDraft("chez-awa", filledDraft)
  quoteCart.mockResolvedValue({ ok: true, cart: waveCart() })
  placeOrder.mockResolvedValue({
    ok: true,
    order: { id: "o1", number: "1049", nextAction: "PAY", paymentToken: "jeton" } as PlacedOrder,
  })
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={["CASH_ON_DELIVERY"]} />)

  const confirm = await screen.findByRole("button", { name: /avec Wave/ })
  expect(confirm.textContent).toMatch(/11\s971/)
  expect(screen.getByRole("radio", { name: /^Wave/ })).toBeChecked()
  expect(screen.getByText(labels.summary.paymentFee)).toBeInTheDocument()

  fireEvent.click(confirm)

  await waitFor(() => expect(push).toHaveBeenCalledWith("/paiement/jeton"))
  expect(placeOrder.mock.calls[0]![0]).toMatchObject({ paymentMethod: "WAVE", expectedPayableAmount: 11_971 })
  expect(window.sessionStorage.getItem("butiki.paiement.ouvrir")).toBe("jeton")
  // La commande reste à payer : le brouillon est gardé pour pouvoir commander autrement.
  expect(window.sessionStorage.getItem("butiki.commande.chez-awa")).not.toBeNull()
})

it("Paiement : à la livraison, ni frais ni page de paiement", async () => {
  storeDraft("chez-awa", filledDraft)
  quoteCart.mockResolvedValue({ ok: true, cart: waveCart() })
  placeOrder.mockResolvedValue({ ok: true, order: { id: "o1", nextAction: "NONE" } as PlacedOrder })
  inShop(<CheckoutPayment slug="chez-awa" shopName="Chez Awa" labels={labels} paymentMethods={["CASH_ON_DELIVERY"]} />)

  await screen.findByRole("button", { name: /avec Wave/ })
  fireEvent.click(screen.getByRole("radio", { name: /À la livraison/ }))
  expect(screen.queryByText(labels.summary.paymentFee)).not.toBeInTheDocument()
  fireEvent.click(screen.getByRole("button", { name: "Confirmer la commande" }))

  await waitFor(() => expect(push).toHaveBeenCalledWith("/commande/confirmation"))
  expect(placeOrder.mock.calls[0]![0]).toMatchObject({
    paymentMethod: "CASH_ON_DELIVERY",
    expectedPayableAmount: 11_500,
  })
})

it("Confirmation : affiche le numéro, le récapitulatif et le montant à régler", async () => {
  finishOrder("chez-awa", {
    id: "o1",
    number: "1049",
    status: "PENDING_PAYMENT",
    paymentMethod: "CASH_ON_DELIVERY",
    createdAt: "2026-12-11T10:00:00Z",
    customer: { name: "Awa K.", phone: "+2250712345678" },
    delivery: {
      method: "HOME",
      area: "Cocody",
      district: "Riviera 2",
      landmark: "portail bleu",
      zoneName: "Abidjan nord",
      delay: "2 h",
      feeAmount: 1500,
      free: false,
    },
    lines: [{ productId: "p1", name: "Pagne wax", quantity: 2, unitPriceAmount: 5000, totalAmount: 10_000 }],
    subtotalAmount: 10_000,
    discountAmount: 0,
    deliveryAmount: 1500,
    totalAmount: 11_500,
    paymentFeeAmount: 0,
    payableAmount: 11_500,
    currency: "XOF",
    nextAction: "NONE",
  })
  render(<OrderConfirmation buyer={buyer.offer} slug="chez-awa" country="CI" labels={labels} />)

  expect(await screen.findByText("Commande n° 1049")).toBeInTheDocument()
  expect(screen.getByText(/Merci Awa K\./)).toBeInTheDocument()
  expect(screen.getByText(/SMS au/).textContent?.replace(/\u00a0/g, " ")).toContain("+225 07 12 34 56 78")
  expect(screen.getByText("Pagne wax")).toBeInTheDocument()
  expect(screen.getByText(/Livraison à Cocody, Riviera 2/)).toBeInTheDocument()
  expect(screen.getByText(/portail bleu/)).toBeInTheDocument()
})

const TOKEN = "AbCdEfGhIjKlMnOpQrStUvWxYz0123456789-_AbCde"

function receipt(trackingToken?: string): PlacedOrder {
  return {
    id: "o1",
    number: "1049",
    status: "PENDING_PAYMENT",
    paymentMethod: "CASH_ON_DELIVERY",
    createdAt: "2026-12-11T10:00:00Z",
    customer: { name: "Awa K.", phone: "+2250712345678" },
    delivery: { method: "PICKUP", feeAmount: 0, free: false },
    lines: [{ productId: "p1", name: "Pagne wax", quantity: 1, unitPriceAmount: 5000, totalAmount: 5000 }],
    subtotalAmount: 5000,
    discountAmount: 0,
    deliveryAmount: 0,
    totalAmount: 5000,
    paymentFeeAmount: 0,
    payableAmount: 5000,
    currency: "XOF",
    nextAction: "NONE",
    trackingToken,
  }
}

it("Confirmation : affiche le lien de suivi sur le domaine de la boutique et permet de le copier", async () => {
  finishOrder("chez-awa", receipt(TOKEN))
  const writeText = vi.fn().mockResolvedValue(undefined)
  Object.defineProperty(navigator, "clipboard", { value: { writeText }, configurable: true })
  render(<OrderConfirmation buyer={buyer.offer} slug="chez-awa" country="CI" labels={labels} />)

  const url = `${window.location.origin}/suivi/${TOKEN}`
  expect(await screen.findByRole("heading", { name: labels.confirmation.trackingTitle })).toBeInTheDocument()
  expect(
    screen.getAllByRole("link", { name: new RegExp(`${TOKEN}|${labels.confirmation.trackingOpen}`) }),
  ).toHaveLength(2)
  expect(screen.getByRole("link", { name: url })).toHaveAttribute("href", url)

  fireEvent.click(screen.getByRole("button", { name: labels.confirmation.trackingCopy }))
  await waitFor(() => expect(writeText).toHaveBeenCalledWith(url))
  expect(await screen.findByText(labels.confirmation.trackingCopied)).toBeInTheDocument()
})

it("Confirmation : sans jeton (renvoi de la même commande), pas de lien de suivi", async () => {
  finishOrder("chez-awa", receipt())
  render(<OrderConfirmation buyer={buyer.offer} slug="chez-awa" country="CI" labels={labels} />)

  await screen.findByText("Commande n° 1049")
  expect(screen.queryByText(labels.confirmation.trackingTitle)).not.toBeInTheDocument()
})

it("Confirmation : sans accusé gardé, propose de retourner à la boutique", async () => {
  render(<OrderConfirmation buyer={buyer.offer} slug="chez-awa" country="CI" labels={labels} />)

  expect(await screen.findByText(labels.confirmation.none)).toBeInTheDocument()
})

it("Livraison : une boutique sénégalaise demande un numéro sénégalais et affiche les frais dans sa devise", async () => {
  render(
    <CartProvider
      slug="chez-awa"
      locale="fr"
      country="SN"
      currency="XOF"
      labels={{ cart: messages.fr.vitrine.cart, product: messages.fr.vitrine.product }}
    >
      <CheckoutDeliveryForm buyer={buyer.checkout} slug="chez-awa" labels={labels} delivery={delivery} />
    </CartProvider>,
  )
  await screen.findByRole("heading", { name: "Livraison", level: 1 })

  fireEvent.change(screen.getByLabelText("Téléphone"), { target: { value: "07 12 34 56 78" } })
  fireEvent.click(screen.getByRole("button", { name: "Continuer vers le paiement" }))

  expect(await screen.findByText("Indiquez un numéro à 9 chiffres, par exemple 77 123 45 67.")).toBeInTheDocument()
  expect(push).not.toHaveBeenCalled()
})

const points = [
  { id: "pt1", name: "Marché d’Adjamé", address: "Allée 3", area: "Adjamé", hours: "Lun–Sam", active: true },
  { id: "pt2", name: "Gare de Koumassi", address: "Rue 12", active: true },
]
const withPoints = (pickupPoints = points) => ({ ...delivery, pickupPoints })

function fillPickup() {
  fireEvent.click(screen.getByRole("radio", { name: /Retrait à la boutique/ }))
  fireEvent.change(screen.getByLabelText("Nom et prénom"), { target: { value: "Awa K." } })
  fireEvent.change(screen.getByLabelText("Téléphone"), { target: { value: "0712345678" } })
}
const savedDraft = () => JSON.parse(window.sessionStorage.getItem("butiki.commande.chez-awa")!)

it("Livraison : avec plusieurs points de retrait, il faut en choisir un", async () => {
  inShop(<CheckoutDeliveryForm buyer={buyer.checkout} slug="chez-awa" labels={labels} delivery={withPoints()} />)
  await screen.findByRole("heading", { name: "Livraison", level: 1 })
  fillPickup()
  fireEvent.click(screen.getByRole("button", { name: "Continuer vers le paiement" }))

  expect(await screen.findByText(labels.delivery.pickupPointError)).toBeInTheDocument()
  expect(push).not.toHaveBeenCalled()

  fireEvent.click(screen.getByRole("radio", { name: /Gare de Koumassi/ }))
  fireEvent.click(screen.getByRole("button", { name: "Continuer vers le paiement" }))

  await waitFor(() => expect(push).toHaveBeenCalledWith("/commande/paiement"))
  expect(savedDraft()).toMatchObject({ method: "PICKUP", pickupPointId: "pt2" })
})

it("Livraison : le seul point de retrait est choisi d'office", async () => {
  inShop(
    <CheckoutDeliveryForm
      buyer={buyer.checkout}
      slug="chez-awa"
      labels={labels}
      delivery={withPoints(points.slice(0, 1))}
    />,
  )
  await screen.findByRole("heading", { name: "Livraison", level: 1 })
  fillPickup()

  expect(screen.getByRole("radio", { name: /Marché d’Adjamé/ })).toBeChecked()
  fireEvent.click(screen.getByRole("button", { name: "Continuer vers le paiement" }))

  await waitFor(() => expect(push).toHaveBeenCalledWith("/commande/paiement"))
  expect(savedDraft()).toMatchObject({ pickupPointId: "pt1" })
})

it("Paiement : envoie le point choisi et propose d'en changer s'il n'est plus proposé", async () => {
  storeDraft("chez-awa", { ...filledDraft, method: "PICKUP", pickupPointId: "pt2" })
  placeOrder.mockResolvedValue({ ok: false, reason: "pickup-point-unavailable" })
  inShop(
    <CheckoutPayment
      slug="chez-awa"
      shopName="Chez Awa"
      labels={labels}
      paymentMethods={["CASH_ON_DELIVERY"]}
      pickupPoints={points}
    />,
  )
  const confirm = await screen.findByRole("button", { name: "Confirmer la commande" })
  await waitFor(() => expect(confirm).toBeEnabled())
  expect(screen.getByText("Gare de Koumassi, Rue 12")).toBeInTheDocument()
  expect(quoteCart.mock.calls[0]![2]).toMatchObject({ method: "PICKUP", pickupPointId: "pt2" })

  fireEvent.click(confirm)

  expect(await screen.findByRole("link", { name: labels.errors.choosePickupPoint })).toHaveAttribute(
    "href",
    "/commande",
  )
  expect(placeOrder.mock.calls[0]![0].delivery).toEqual({ method: "PICKUP", pickupPointId: "pt2" })
})

it("Confirmation : nomme le point de retrait", async () => {
  const order = receipt()
  finishOrder("chez-awa", {
    ...order,
    delivery: { ...order.delivery, pickupName: "Marché d’Adjamé", pickupAddress: "Allée 3, Adjamé" },
  })
  render(<OrderConfirmation buyer={buyer.offer} slug="chez-awa" country="CI" labels={labels} />)

  expect(await screen.findByRole("heading", { name: /Marché d’Adjamé/ })).toBeInTheDocument()
  expect(screen.getByText("Allée 3, Adjamé")).toBeInTheDocument()
})

it("Livraison : un acheteur connecté retrouve ses adresses des communes livrées", async () => {
  document.cookie = "butiki_client_connu=1"
  savedAddresses.mockResolvedValue([
    { area: "Ailleurs", district: "Centre" },
    { area: "Koumassi", district: "Remblais", landmark: "porte verte" },
    { area: "Cocody", district: "Angré" },
  ])
  inShop(<CheckoutDeliveryForm buyer={buyer.checkout} slug="chez-awa" labels={labels} delivery={delivery} />)

  await waitFor(() => expect(screen.getByLabelText("Quartier")).toHaveValue("Remblais"))
  expect(screen.getByLabelText("Commune")).toHaveValue("Koumassi")
  expect(screen.queryByRole("button", { name: /Ailleurs/ })).not.toBeInTheDocument()

  fireEvent.click(screen.getByRole("button", { name: "Angré, Cocody" }))
  expect(screen.getByLabelText("Quartier")).toHaveValue("Angré")
  expect(screen.getByLabelText("Repère")).toHaveValue("")
})

it("Livraison : un invité ne déclenche aucun appel", async () => {
  inShop(<CheckoutDeliveryForm buyer={buyer.checkout} slug="chez-awa" labels={labels} delivery={delivery} />)
  await screen.findByRole("heading", { name: "Livraison", level: 1 })

  expect(savedAddresses).not.toHaveBeenCalled()
})
