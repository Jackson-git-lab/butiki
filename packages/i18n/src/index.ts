import { COUNTRIES } from "@butiki/ui/lib/countries"
import en from "../messages/en.json"
import fr from "../messages/fr.json"

export const locales = ["fr", "en"] as const
export type Locale = (typeof locales)[number]
export const defaultLocale: Locale = "fr"

/** Le français sert de référence : l'anglais doit avoir exactement les mêmes clés. */
export type Messages = typeof fr
export const messages: Record<Locale, Messages> = { fr, en }

export const isLocale = (value: unknown): value is Locale => locales.includes(value as Locale)

/**
 * Langue de l'interface : celle que la personne a choisie, sinon celle du pays de la boutique
 * (anglais en Gambie, en Sierra Leone et en Ouganda), sinon le français.
 */
export function resolveLocale({ country, chosen }: { country?: string | null; chosen?: string | null }): Locale {
  if (isLocale(chosen)) return chosen
  return COUNTRIES.find((c) => c.code === country)?.lang ?? defaultLocale
}
