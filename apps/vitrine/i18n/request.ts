import { messages, resolveLocale } from "@butiki/i18n"
import { getRequestConfig } from "next-intl/server"

/**
 * Langue de la vitrine : celle du pays de la boutique. Une boutique n'a qu'une langue,
 * donc pas de préfixe /fr ou /en dans les adresses.
 * Le pays viendra de la boutique chargée depuis l'API ; en attendant, SHOP_COUNTRY (CI par défaut).
 */
export default getRequestConfig(async () => {
  const locale = resolveLocale({ country: process.env.SHOP_COUNTRY })
  const { common, vitrine } = messages[locale]
  // Seuls les textes de la vitrine partent vers le navigateur, pas ceux du back-office.
  return { locale, messages: { common, vitrine } }
})
