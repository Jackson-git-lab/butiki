import { randomUUID } from "node:crypto"
import { publicApi } from "./api"
import type { SeededShop } from "./seed"

export interface PlacedOrder {
  id: string
  number: string
  status: string
  payableAmount: number
  trackingToken: string
  paymentToken: string
  customerPhone: string
}

/** Commande d'un client : un produit (ou deux exemplaires), retrait en boutique, payée par Wave. */
export async function placeWaveOrder(shop: SeededShop, quantity = 1): Promise<PlacedOrder> {
  const client = await publicApi()
  try {
    const product = shop.products[0]!
    const cartId = randomUUID()
    const line = { productId: product.id, variantId: null, quantity, seenPriceAmount: product.priceAmount }
    await client.send("PUT", `/public/shops/${shop.slug}/carts/${cartId}?pickup=true`, { lines: [line] })
    // Les moyens de paiement et leurs frais ne sont rendus qu'à la validation du panier, livraison choisie.
    const cart = await client.send<{ paymentOptions?: { method: string; payableAmount: number }[] }>(
      "POST",
      `/public/shops/${shop.slug}/carts/${cartId}/validate?pickup=true`,
      {},
    )
    const wave = cart.paymentOptions?.find((option) => option.method === "WAVE")
    if (!wave) throw new Error("Wave n'est pas proposé : le paiement en ligne n'est pas prêt")

    const customerPhone = "+2250700000099"
    const order = await client.send<Omit<PlacedOrder, "customerPhone"> & { nextAction: string }>(
      "POST",
      "/orders",
      {
        shopSlug: shop.slug,
        cartId,
        lines: [line],
        customer: { name: "Koffi Client", phone: customerPhone },
        delivery: { method: "PICKUP" },
        paymentMethod: "WAVE",
        expectedPayableAmount: wave.payableAmount,
        smsMarketingConsent: false,
      },
      { "Idempotency-Key": randomUUID() },
    )
    return { ...order, customerPhone }
  } finally {
    await client.dispose()
  }
}
