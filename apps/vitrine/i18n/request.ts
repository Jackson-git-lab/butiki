import { messages, resolveLocale } from "@butiki/i18n"
import { getRequestConfig } from "next-intl/server"
import { slug as shopSlug } from "next/root-params"
import { loadShop } from "../lib/storefront"

/**
 * Langue de la vitrine : celle de la boutique. Une boutique n'a qu'une langue, donc pas de préfixe /fr ou /en dans
 * les adresses. L'adresse de la boutique est un paramètre racine : la lire ne rend pas la page dynamique, elle reste
 * en cache (ISR). Hors boutique, français.
 */
export default getRequestConfig(async () => {
  const slug = await shopSlug()
  const shop = slug ? await loadShop(slug) : null
  const locale = resolveLocale({ country: shop?.country, chosen: shop?.locale })
  const { common, vitrine } = messages[locale]
  // Seuls les textes de la vitrine partent vers le navigateur, pas ceux du back-office.
  return { locale, messages: { common, vitrine } }
})
