import type { Product, ProductImage, ProductRequest, ProductStatus } from "./products-api"

/** Une option du produit (Taille, Coloris…) et ses valeurs, dans l'ordre de saisie. */
export interface ProductOption {
  name: string
  values: string[]
}

export interface VariantForm {
  /** Identifiant d'une variante déjà enregistrée, gardé pour que le serveur la reconnaisse. */
  id?: string
  price: number | null
  stock: string
}

export interface ProductForm {
  name: string
  description: string
  images: ProductImage[]
  price: number | null
  compareAt: number | null
  status: Exclude<ProductStatus, "ARCHIVED">
  categoryId: string
  hasOptions: boolean
  options: ProductOption[]
  /** Par combinaison : « M · Bordeaux ». */
  variants: Record<string, VariantForm>
  stock: string
  alertAt: string
  details: { label: string; value: string }[]
}

export const DESCRIPTION_MAX = 1000
export const SEPARATOR = " · "

export const emptyForm = (): ProductForm => ({
  name: "",
  description: "",
  images: [],
  price: null,
  compareAt: null,
  status: "ACTIVE",
  categoryId: "",
  hasOptions: false,
  options: [{ name: "", values: [] }],
  variants: {},
  stock: "0",
  alertAt: "3",
  details: [{ label: "", value: "" }],
})

/** Options remplies, dans l'ordre. */
const filled = (options: ProductOption[]) => options.filter((o) => o.name.trim() && o.values.length)

/** Toutes les combinaisons d'options : Taille × Coloris → « M · Bordeaux »… */
export function combinations(options: ProductOption[]): string[] {
  const list = filled(options)
  if (!list.length) return []
  return list
    .reduce<string[][]>((acc, o) => acc.flatMap((a) => o.values.map((v) => [...a, v])), [[]])
    .map((c) => c.join(SEPARATOR))
}

export const digitsOnly = (v: string) => v.replace(/\D+/g, "")

export function totalStock(form: ProductForm): number {
  const combos = form.hasOptions ? combinations(form.options) : []
  if (!combos.length) return Number(form.stock || 0)
  return combos.reduce((sum, k) => sum + Number(form.variants[k]?.stock || 0), 0)
}

/** Champs à corriger avant l'envoi ; le serveur revérifie tout. */
export function invalidFields(form: ProductForm): ("name" | "price" | "compareAt")[] {
  const invalid: ("name" | "price" | "compareAt")[] = []
  if (form.name.trim().length < 2) invalid.push("name")
  if (form.price == null || form.price <= 0) invalid.push("price")
  if (form.compareAt != null && form.price != null && form.compareAt <= form.price) invalid.push("compareAt")
  return invalid
}

export function toRequest(form: ProductForm, version?: number): ProductRequest {
  const options = filled(form.options)
  const combos = form.hasOptions ? combinations(form.options) : []
  const attributes = Object.fromEntries(
    form.details.filter((d) => d.label.trim() && d.value.trim()).map((d) => [d.label.trim(), d.value.trim()]),
  )
  return {
    name: form.name.trim(),
    description: form.description.trim() || undefined,
    priceAmount: form.price ?? 0,
    compareAtAmount: form.compareAt ?? undefined,
    status: form.status,
    categoryId: form.categoryId || undefined,
    attributes,
    images: form.images,
    stockQuantity: combos.length ? undefined : Number(form.stock || 0),
    lowStockThreshold: Number(form.alertAt || 0),
    variants: combos.map((key) => {
      const values = key.split(SEPARATOR)
      const v = form.variants[key]
      return {
        id: v?.id,
        options: Object.fromEntries(options.map((o, i) => [o.name.trim(), values[i]!])),
        priceAmount: v?.price ?? undefined,
        stockQuantity: Number(v?.stock || 0),
      }
    }),
    version,
  }
}

/** Formulaire rempli depuis un produit enregistré ; les options sont reconstruites à partir des variantes. */
export function fromProduct(product: Product): ProductForm {
  const variants = product.variants ?? []
  const names = variants.length ? Object.keys(variants[0]!.options ?? {}) : []
  const options = names.map((name) => ({
    name,
    values: [...new Set(variants.map((v) => v.options?.[name]).filter((x): x is string => !!x))],
  }))
  const details = Object.entries(product.attributes ?? {}).map(([label, value]) => ({ label, value }))
  return {
    name: product.name ?? "",
    description: product.description ?? "",
    images: product.images ?? [],
    price: product.priceAmount ?? null,
    compareAt: product.compareAtAmount ?? null,
    status: product.status === "DRAFT" ? "DRAFT" : "ACTIVE",
    categoryId: product.categoryId ?? "",
    hasOptions: variants.length > 0,
    options: options.length ? options : [{ name: "", values: [] }],
    variants: Object.fromEntries(
      variants.map((v) => [
        names.map((n) => v.options?.[n]).join(SEPARATOR),
        { id: v.id, price: v.priceAmount ?? null, stock: String(v.stockQuantity ?? 0) },
      ]),
    ),
    stock: String(product.stockQuantity ?? 0),
    alertAt: String(product.lowStockThreshold ?? 0),
    details: details.length ? details : [{ label: "", value: "" }],
  }
}

/**
 * Brouillon d'un nouveau produit, gardé sur l'appareil : si l'onglet se ferme ou si le réseau coupe, rien n'est
 * perdu. Les photos déjà envoyées y sont (ce sont des adresses), pas celles en cours d'envoi.
 */
const draftKey = (shopId: string) => `butiki.produit.${shopId}.nouveau`

export function loadDraft(shopId: string): ProductForm | null {
  try {
    const raw = localStorage.getItem(draftKey(shopId))
    return raw ? { ...emptyForm(), ...(JSON.parse(raw) as Partial<ProductForm>) } : null
  } catch {
    return null
  }
}

export function saveDraft(shopId: string, form: ProductForm) {
  try {
    localStorage.setItem(draftKey(shopId), JSON.stringify(form))
  } catch {
    // Stockage plein ou désactivé : le formulaire marche sans brouillon.
  }
}

export function clearDraft(shopId: string) {
  localStorage.removeItem(draftKey(shopId))
}
