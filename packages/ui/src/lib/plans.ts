/** Les offres sans limite de produits portent ce plafond (migration des offres, côté Commerce). */
const UNLIMITED_PRODUCTS = 1_000_000

export const unlimitedProducts = (max: number) => max >= UNLIMITED_PRODUCTS
