import { mkdirSync, writeFileSync } from "node:fs"
import { dirname, resolve } from "node:path"
import { test } from "@playwright/test"
import { seedShop } from "../support/seed"

/** Fichier lu par les scripts k6 : la boutique et ses produits. */
const output = resolve(process.env.CHARGE_DATA ?? "../charge/.donnees/boutique.json")
const stockQuantity = Number(process.env.CHARGE_STOCK ?? 1_000_000)

test("crée la boutique du test de charge", async () => {
  const shop = await seedShop({ onlinePayments: true, stockQuantity })
  await shop.api.dispose()

  mkdirSync(dirname(output), { recursive: true })
  writeFileSync(output, JSON.stringify({ slug: shop.slug, products: shop.products }, null, 2))
})
