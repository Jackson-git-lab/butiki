/** Offres prévues (cahier des charges). Le paiement de l'abonnement n'est pas encore ouvert. */
export const PLANS = [
  { id: "essential", price: 5000 },
  { id: "pro", price: 15000 },
  { id: "business", price: 40000 },
] as const

type Value = "unlimited" | "none" | "basic" | "detailed" | "email" | "priority"
export type Cell = boolean | Value | number

/** Comparatif : [ligne, Essentiel, Pro, Business]. `soon` : pas encore livré. */
export const COMPARE = [
  {
    group: "shop",
    rows: [
      { key: "shops", cells: [1, 1, 1] },
      { key: "products", cells: [200, "unlimited", "unlimited"] },
      { key: "address", cells: [true, true, true] },
      { key: "domain", cells: [false, true, true], soon: true },
      { key: "look", cells: [true, true, true] },
    ],
  },
  {
    group: "sales",
    rows: [
      { key: "cod", cells: [true, true, true] },
      { key: "online", cells: [true, true, true], soon: true },
      { key: "commission", cells: ["none", "none", "none"] },
      { key: "promo", cells: [true, true, true], soon: true },
      { key: "pickup", cells: [false, false, true], soon: true },
    ],
  },
  {
    group: "management",
    rows: [
      { key: "stats", cells: ["basic", "detailed", "detailed"] },
      { key: "import", cells: [false, true, true], soon: true },
      { key: "whatsapp", cells: [false, true, true], soon: true },
      { key: "staff", cells: [false, 3, 10], soon: true },
      { key: "accounting", cells: [false, false, true], soon: true },
      { key: "support", cells: ["email", "email", "priority"] },
    ],
  },
] as const satisfies ReadonlyArray<{
  group: string
  rows: ReadonlyArray<{ key: string; cells: readonly [Cell, Cell, Cell]; soon?: boolean }>
}>
