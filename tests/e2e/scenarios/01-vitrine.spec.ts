import { expect, test } from "@playwright/test"
import { shopUrl } from "../support/env"
import { seedShop, type SeededShop } from "../support/seed"

let shop: SeededShop

test.beforeAll(async () => {
  shop = await seedShop()
})

test.afterAll(async () => {
  await shop?.api.dispose()
})

test("la boutique publiée montre ses cinq produits", async ({ page }) => {
  await page.goto(shopUrl(shop.slug, "/produits"))

  for (const product of shop.products) {
    await expect(page.getByRole("link", { name: product.name })).toBeVisible()
  }
  await expect(page.locator("a[href^='/produits/']").filter({ hasText: /\S/ })).toHaveCount(5)
})

test("la fiche d'un produit permet de l'ajouter au panier", async ({ page }) => {
  const product = shop.products[0]!
  await page.goto(shopUrl(shop.slug, "/produits"))
  await page.getByRole("link", { name: product.name }).click()

  await expect(page.getByRole("heading", { name: product.name })).toBeVisible()
  await page.getByRole("button", { name: "Ajouter au panier" }).click()
  await expect(page.getByText("Ajouté au panier.")).toBeVisible()
})
