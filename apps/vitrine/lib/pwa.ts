import { resolveLocale } from "@butiki/i18n"
import type { PublicShop } from "./storefront"

export const DEFAULT_COLOR = "#3a2fa8"

/** Couleur de la boutique si c'est bien un #rrggbb (le champ est libre côté commerçant), sinon celle de Butiki. */
export const safeColor = (value: string | null | undefined) =>
  value && /^#[0-9a-f]{6}$/i.test(value) ? value.toLowerCase() : DEFAULT_COLOR

/** Blanc ou noir, selon ce qui se lit le mieux sur cette couleur (contraste WCAG). */
export function readableOn(color: string): "#ffffff" | "#111111" {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const channel = parseInt(color.slice(i, i + 2), 16) / 255
    return channel <= 0.03928 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4
  }) as [number, number, number]
  const luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
  return luminance > 0.179 ? "#111111" : "#ffffff"
}

export interface WebManifest {
  id: string
  name: string
  short_name: string
  description?: string
  lang: string
  dir: "ltr"
  start_url: string
  scope: string
  display: "standalone"
  background_color: string
  theme_color: string
  icons: { src: string; sizes: string; type: string; purpose: "any" | "maskable" }[]
}

const BUTIKI_ICONS: WebManifest["icons"] = [
  { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
  { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
  { src: "/icons/icon-maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
]

const SHOP_ICONS: WebManifest["icons"] = [
  { src: "/icone/192", sizes: "192x192", type: "image/png", purpose: "any" },
  { src: "/icone/512", sizes: "512x512", type: "image/png", purpose: "any" },
  { src: "/icone/maskable", sizes: "512x512", type: "image/png", purpose: "maskable" },
]

/**
 * Manifeste de l'application installée : celui de la boutique (nom, couleur, icône), pour que le client installe la
 * boutique et non Butiki. Sans boutique, l'identité de Butiki.
 */
export function buildManifest(shop: PublicShop | null): WebManifest {
  const shared = {
    id: "/",
    dir: "ltr",
    start_url: "/",
    scope: "/",
    display: "standalone",
    background_color: "#ffffff",
  } as const
  if (!shop?.name) {
    return {
      ...shared,
      name: "Butiki",
      short_name: "Butiki",
      lang: "fr",
      theme_color: DEFAULT_COLOR,
      icons: BUTIKI_ICONS,
    }
  }
  return {
    ...shared,
    name: shop.name,
    short_name: shop.name.length > 12 ? shop.name.slice(0, 12).trimEnd() : shop.name,
    description: shop.theme?.tagline || undefined,
    lang: resolveLocale({ country: shop.country, chosen: shop.locale }),
    theme_color: safeColor(shop.theme?.primaryColor),
    icons: SHOP_ICONS,
  }
}
