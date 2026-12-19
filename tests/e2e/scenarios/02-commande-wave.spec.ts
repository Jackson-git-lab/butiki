import { expect, test } from "@playwright/test"
import { merchantOrder, type MerchantOrder } from "../support/api"
import { shopUrl } from "../support/env"
import { messagesTo } from "../support/mailbox"
import { seedShop, type SeededShop } from "../support/seed"
import { eventually } from "../support/wait"

let shop: SeededShop

test.beforeAll(async () => {
  shop = await seedShop({ onlinePayments: true })
})

test.afterAll(async () => {
  await shop?.api.dispose()
})

test("une commande payée par Wave passe à « payée » et le commerçant est prévenu", async ({ page }) => {
  const product = shop.products[0]!
  // Après le paiement, le faux Jèko renvoie vers une adresse HTTPS hors de la pile : on ne la suit pas.
  await page.route(/^https:\/\//, (route) => route.abort())

  await page.goto(shopUrl(shop.slug, "/produits"))
  await page.getByRole("link", { name: product.name }).click()
  await page.getByRole("button", { name: "Ajouter au panier" }).click()
  await expect(page.getByText("Ajouté au panier.")).toBeVisible()

  await page.goto(shopUrl(shop.slug, "/panier"))
  await page.getByRole("link", { name: "Commander" }).click()

  await page.getByLabel("Nom et prénom").fill("Koffi Client")
  await page.getByLabel("Téléphone").fill("0700000099")
  await page.getByLabel("Retrait à la boutique").check()
  await page.getByRole("button", { name: "Continuer vers le paiement" }).click()

  await page.getByRole("radio", { name: /Wave/ }).check()
  await page.getByRole("button", { name: /avec Wave/ }).click()

  // Page de paiement du faux Jèko, ouverte par la vitrine.
  await page.waitForURL(/\/sim\/pay\//)
  await page.getByRole("button", { name: "Payer", exact: true }).click()

  // Le webhook fait passer la commande à « payée » chez le commerçant.
  const order = await eventually(async () => {
    const page = await shop.api.get<{ items: { id: string; status: string }[] }>(`/shops/${shop.shopId}/orders`)
    return page.items.find((o) => o.status === "PAID")
  }, "la commande payée")
  const detail: MerchantOrder = await merchantOrder(shop.api, shop.shopId, order.id)
  expect(detail.status).toBe("PAID")
  expect(detail.history.filter((change) => change.to === "PAID")).toHaveLength(1)

  // Le commerçant est prévenu par e-mail : nouvelle commande, puis reversement.
  await eventually(
    async () => (await messagesTo(shop.email)).some((m) => m.Subject.includes(detail.number)),
    `l'e-mail de nouvelle commande ${detail.number}`,
  )
})
