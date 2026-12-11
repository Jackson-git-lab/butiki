import type { PublicShop } from "./storefront"

/**
 * Pays (téléphones) et devise (montants) de la boutique, passés en paramètre jusqu'aux composants : le serveur rend
 * plusieurs boutiques, rien n'est global. Commerce renvoie toujours les deux ; le repli est le pays par défaut d'une
 * boutique en base.
 */
export interface Market {
  country: string
  currency: string
}

export const shopMarket = (shop: Pick<PublicShop, "country" | "currency">): Market => ({
  country: shop.country ?? "CI",
  currency: shop.currency ?? "XOF",
})
